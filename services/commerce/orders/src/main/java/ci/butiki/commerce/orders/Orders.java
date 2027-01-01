package ci.butiki.commerce.orders;

import ci.butiki.commerce.catalog.StockReservations;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import ci.butiki.commerce.tenancy.ShopProfile;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Création des commandes et changements de statut de la boutique courante.
 *
 * <p>Chaque changement écrit son événement dans {@code orders.outbox_events} dans la même transaction (patron
 * outbox) : une commande ne peut pas changer sans que l'événement existe, ni l'inverse. Le relais de l'application
 * le publie ensuite sur RabbitMQ.
 *
 * <p>Le stock est réservé à la création par {@link Checkout}, rendu à l'annulation, et définitivement sorti au
 * paiement en ligne ou, sinon, à la remise au client.
 */
@Service
public class Orders {

    static final String ORDER_CREATED = "commerce.order.created";
    static final String ORDER_AWAITING_PAYMENT = "commerce.order.awaiting-payment";
    static final String ORDER_PAID = "commerce.order.paid";
    static final String ORDER_PAYMENT_DECLINED = "commerce.order.payment-declined";
    static final String ORDER_PREPARING = "commerce.order.preparing";
    static final String ORDER_SHIPPED = "commerce.order.shipped";
    static final String ORDER_DELIVERED = "commerce.order.delivered";
    static final String ORDER_CANCELLED = "commerce.order.cancelled";
    static final String ORDER_REFUNDED = "commerce.order.refunded";

    private final OrderRepository orders;
    private final OrderEventRepository outbox;
    private final StockReservations stock;
    private final Clock clock;
    private final OnlinePaymentProperties payments;
    private final PromoRedemptions promos;
    private final CustomerRegistry customers;
    private final ShopDirectory directory;

    Orders(
            OrderRepository orders,
            OrderEventRepository outbox,
            StockReservations stock,
            Clock clock,
            OnlinePaymentProperties payments,
            PromoRedemptions promos,
            CustomerRegistry customers,
            ShopDirectory directory) {
        this.directory = directory;
        this.orders = orders;
        this.outbox = outbox;
        this.stock = stock;
        this.clock = clock;
        this.payments = payments;
        this.promos = promos;
        this.customers = customers;
    }

    @Transactional
    public Order place(NewOrder request) {
        Instant now = clock.instant();
        // Le client de la boutique est retrouvé ou créé dans la transaction de la commande : soit les deux, soit aucun.
        UUID customerId = customers.reconcile(
                request.customer(),
                null,
                request.currency().getCurrencyCode(),
                request.smsMarketingConsent(),
                request.smsConsentVersion(),
                now);
        Order order = new Order(
                ShopContext.require(),
                request.number(),
                request.paymentMethod(),
                request.customer(),
                request.lines(),
                request.deliveryAmount(),
                request.currency(),
                request.delivery(),
                request.smsMarketingConsent(),
                request.idempotencyKey(),
                request.requestHash(),
                request.discountAmount(),
                request.promoCode(),
                now);
        order.attachTo(customerId);
        if (request.charge() != null) {
            order.charge(request.charge());
        }
        orders.save(order);
        // Les contraintes de la base (clé d'idempotence, numéro) refusent la commande ici, avant l'événement.
        orders.flush();
        customers.rememberAddress(customerId, request.delivery());
        customers.refreshStats(order);
        publish(order, ORDER_CREATED, created(order, request.shop(), request.clientIpHash()));
        return order;
    }

    /**
     * Demande le paiement en ligne de la commande à Paiements. À appeler dans la transaction qui l'a créée, une fois
     * le stock réservé.
     *
     * @param expiresAt fin de la réservation du stock
     */
    @Transactional
    public void awaitPayment(Order order, Instant expiresAt, ShopProfile shop) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", order.getId().toString());
        data.put("orderNumber", order.getNumber());
        data.put("method", order.getPaymentMethod().name());
        data.put("merchantAmount", order.getTotalAmount());
        data.put("feeAmount", order.getPaymentFeeAmount());
        data.put("grossAmount", order.getPayableAmount());
        data.put("currency", order.getCurrency());
        data.put("collectionRateBps", order.getCollectionRateBps());
        data.put("payoutRateBps", order.getPayoutRateBps());
        data.put("expiresAt", expiresAt.toString());
        data.put("shopSlug", shop.slug());
        data.put(
                "shopHost",
                directory.primaryHostOf(order.getShopId()).orElseGet(() -> shop.slug() + "." + payments.rootDomain()));
        publish(order, ORDER_AWAITING_PAYMENT, data);
    }

    @Transactional(readOnly = true)
    public Order get(UUID orderId) {
        return orders.findById(new OrderKey(ShopContext.require(), orderId))
                .orElseThrow(() -> new NoSuchElementException("Commande inconnue : " + orderId));
    }

    /** Change le statut ; une annulation passe par {@link #cancel}, pour en donner la raison. */
    @Transactional
    public Order changeStatus(UUID orderId, OrderStatus target, Actor actor) {
        if (target == OrderStatus.CANCELLED) {
            throw new IllegalArgumentException("Annulation : utiliser cancel() avec une raison");
        }
        Order order = get(orderId);
        order.changeStatus(target, actor, null, clock.instant());
        switch (target) {
            case PAID -> publish(order, ORDER_PAID, paid(order));
            case PREPARING -> publish(order, ORDER_PREPARING, progress(order));
            case SHIPPED -> publish(order, ORDER_SHIPPED, progress(order));
            case DELIVERED -> publish(order, ORDER_DELIVERED, progress(order));
            default -> {}
        }
        if (target == OrderStatus.PAID || target == OrderStatus.DELIVERED) {
            // Payée ou remise : le stock réservé est définitivement sorti, il n'expire plus.
            stock.consume(orderId);
        }
        return order;
    }

    @Transactional
    public Order cancel(UUID orderId, CancellationReason reason, Actor actor) {
        Order order = get(orderId);
        order.changeStatus(OrderStatus.CANCELLED, actor, reason.name(), clock.instant());
        // Dans la même transaction : la commande n'est pas annulée sans que son stock soit rendu.
        stock.release(orderId);
        // Le code promo de la commande est rendu au même moment ; sans effet si la commande n'en avait pas.
        promos.release(orderId);
        customers.refreshStats(order);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", order.getId().toString());
        data.put("reason", reason.name());
        publish(order, ORDER_CANCELLED, data);
        return order;
    }

    /**
     * Rembourse la commande : elle passe {@code REFUNDED} et Paiements est prévenu du mode demandé, dans la même
     * transaction. Redemander le remboursement d'une commande déjà remboursée ne change rien, sans second événement :
     * l'argent ne peut partir qu'une fois. Une exception : demandée depuis le magasin, elle peut encore être déclarée
     * remboursée par le commerçant, quand le transfert est bloqué ; Paiements ne retient la déclaration que si rien
     * n'est parti.
     *
     * @throws RefundRejectedException demande incohérente avec la commande ou avec son paiement
     * @throws IllegalTransitionException la commande ne peut pas être remboursée dans son état
     */
    @Transactional
    public Order refund(UUID orderId, RefundRequest request, Actor actor) {
        Order order = get(orderId);
        boolean refunded = order.getStatus() == OrderStatus.REFUNDED;
        boolean declaredAfterTransfer =
                refunded && request.mode() == RefundMode.DECLARED_BY_MERCHANT && order.isRefundedFromStore();
        if (refunded && !declaredAfterTransfer) {
            return order;
        }
        validate(order, request);
        if (!refunded) {
            order.changeStatus(OrderStatus.REFUNDED, actor, request.mode().name(), clock.instant());
            customers.refreshStats(order);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", order.getId().toString());
        data.put("orderNumber", order.getNumber());
        data.put("mode", request.mode().name());
        data.put("totalAmount", order.getTotalAmount());
        data.put("currency", order.getCurrency());
        if (order.getPaymentId() != null) {
            data.put("paymentId", order.getPaymentId().toString());
        }
        if (request.mode() == RefundMode.DECLARED_BY_MERCHANT) {
            data.put("amount", request.amount());
            data.put("declaredOn", request.declaredOn().toString());
        }
        publish(order, ORDER_REFUNDED, data);
        return order;
    }

    private void validate(Order order, RefundRequest request) {
        List<String> fields = new ArrayList<>();
        if (request.mode() == RefundMode.TRANSFER_FROM_STORE) {
            // Rendre l'argent du magasin suppose un paiement en ligne reçu ; le montant est celui du prix, jamais
            // choisi.
            if (order.getPaymentId() == null) {
                fields.add("mode");
            }
            if (request.amount() != null) {
                fields.add("amount");
            }
            if (request.declaredOn() != null) {
                fields.add("declaredOn");
            }
        } else {
            if (request.amount() == null || request.amount() > order.getTotalAmount()) {
                fields.add("amount");
            }
            if (request.declaredOn() == null
                    || request.declaredOn()
                            .isAfter(clock.instant().atOffset(ZoneOffset.UTC).toLocalDate())) {
                fields.add("declaredOn");
            }
        }
        if (!fields.isEmpty()) {
            throw new RefundRejectedException(fields);
        }
    }

    /**
     * Applique un paiement confirmé. La commande en attente est payée ; annulée à l'expiration de sa réservation,
     * elle est reprise si le stock est encore là. Sinon le paiement est refusé, pour que Paiements le rembourse.
     * Redonner le même paiement ne change rien.
     *
     * @param retake faux quand le stock vient de manquer : le paiement tardif est alors refusé
     * @throws ci.butiki.commerce.catalog.StockUnavailableException le stock ne permet plus la reprise ; la
     *     transaction est à annuler, puis à refaire sans reprise
     */
    @Transactional
    void confirmPayment(ConfirmedPayment payment, boolean retake) {
        UUID orderId = payment.orderId();
        // La réservation d'abord : l'expiration ou une annulation en cours se terminent avant la lecture.
        stock.lock(orderId);
        Order order = get(orderId);
        if (!order.getPaymentMethod().isOnline()
                || payment.amount() != order.getTotalAmount()
                || !order.getCurrency().equals(payment.currency())) {
            throw new IllegalArgumentException("Paiement incohérent avec la commande " + orderId);
        }
        if (payment.paymentId().equals(order.getPaymentId())) {
            return;
        }
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            order.recordPayment(payment.paymentId(), payment.late());
            changeStatus(orderId, OrderStatus.PAID, Actor.SYSTEM);
        } else if (retake && order.isCancelledForLackOfPayment()) {
            stock.retake(orderId);
            promos.resume(orderId);
            order.resume(clock.instant());
            customers.refreshStats(order);
            order.recordPayment(payment.paymentId(), true);
            publish(order, ORDER_PAID, paid(order));
        } else {
            decline(order, payment);
        }
    }

    private void decline(Order order, ConfirmedPayment payment) {
        String reason;
        if (order.isCancelledForLackOfPayment()) {
            reason = "STOCK_INSUFFICIENT";
        } else {
            reason = order.getStatus() == OrderStatus.CANCELLED ? "ORDER_CANCELLED" : "ALREADY_PAID";
        }
        if (order.getPaymentId() == null) {
            order.recordPayment(payment.paymentId(), false);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", order.getId().toString());
        data.put("orderNumber", order.getNumber());
        data.put("paymentId", payment.paymentId().toString());
        data.put("amount", payment.amount());
        data.put("currency", payment.currency());
        data.put("reason", reason);
        publish(order, ORDER_PAYMENT_DECLINED, data);
    }

    private void publish(Order order, String type, Map<String, Object> data) {
        outbox.save(new OrderEvent(order.getShopId(), type, 1, data, clock.instant()));
    }

    private static Map<String, Object> created(Order order, ShopProfile shop, String clientIpHash) {
        List<Map<String, Object>> lines = order.getLines().stream()
                .map(line -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("productId", line.getProductId().toString());
                    if (line.getVariantId() != null) {
                        item.put("variantId", line.getVariantId().toString());
                    }
                    item.put("quantity", line.getQuantity());
                    item.put("unitPriceAmount", line.getUnitPriceAmount());
                    return item;
                })
                .toList();
        Customer customer = order.getCustomer();
        Map<String, Object> buyer = new LinkedHashMap<>();
        if (customer.accountId() != null) {
            buyer.put("accountId", customer.accountId().toString());
        }
        buyer.put("phone", customer.phone());
        if (customer.name() != null) {
            buyer.put("name", customer.name());
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", order.getId().toString());
        data.put("orderNumber", order.getNumber());
        data.put("lines", lines);
        data.put("totalAmount", order.getTotalAmount());
        if (order.getPromoCode() != null) {
            data.put("discountAmount", order.getDiscountAmount());
            data.put("promoCode", order.getPromoCode());
        }
        data.put("currency", order.getCurrency());
        data.put("paymentMethod", order.getPaymentMethod().name());
        data.put("customer", buyer);
        if (clientIpHash != null) {
            data.put("clientIpHash", clientIpHash);
        }
        if (shop != null) {
            // Ce qu'il faut pour écrire au client et au commerçant sans rappeler Commerce.
            data.put("shopName", shop.name());
            data.put("shopSlug", shop.slug());
            data.put("shopCountry", shop.country().code());
            if (shop.contactPhone() != null) {
                data.put("merchant", merchant(shop));
            }
        }
        DeliveryAddress address = order.getDelivery();
        if (address != null) {
            // Le repère reste dans la commande : il n'a rien à faire dans un événement lu par d'autres services.
            Map<String, Object> delivery = new LinkedHashMap<>();
            delivery.put("method", address.getMethod().name());
            if (address.getArea() != null) {
                delivery.put("area", address.getArea());
                delivery.put("district", address.getDistrict());
            }
            if (address.getPickupName() != null) {
                delivery.put("pickupName", address.getPickupName());
            }
            delivery.put("feeAmount", order.getDeliveryAmount());
            data.put("delivery", delivery);
        }
        data.put("createdAt", order.getHistory().get(0).getChangedAt().toString());
        return data;
    }

    /** Contact du commerçant dans les événements ; à n'appeler que si la boutique a un téléphone. */
    static Map<String, Object> merchant(ShopProfile shop) {
        Map<String, Object> merchant = new LinkedHashMap<>();
        merchant.put("phone", shop.contactPhone());
        if (shop.contactEmail() != null) {
            merchant.put("email", shop.contactEmail());
        }
        return merchant;
    }

    /** Données des événements d'avancement (préparation, expédition, remise) : la commande, sans plus. */
    private static Map<String, Object> progress(Order order) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", order.getId().toString());
        data.put("orderNumber", order.getNumber());
        return data;
    }

    private static Map<String, Object> paid(Order order) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", order.getId().toString());
        data.put("orderNumber", order.getNumber());
        data.put("totalAmount", order.getTotalAmount());
        data.put("currency", order.getCurrency());
        if (order.getPaymentId() != null) {
            data.put("paymentId", order.getPaymentId().toString());
        }
        return data;
    }
}
