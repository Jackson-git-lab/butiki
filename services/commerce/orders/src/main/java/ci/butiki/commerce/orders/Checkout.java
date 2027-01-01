package ci.butiki.commerce.orders;

import ci.butiki.commerce.catalog.StockReservations;
import ci.butiki.commerce.catalog.StockUnavailableException;
import ci.butiki.commerce.orders.OrderRejectedException.Reason;
import ci.butiki.commerce.payment.OnlineCharge;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import ci.butiki.commerce.tenancy.ShopProfile;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Création d'une commande à partir de ce que le client envoie. Le navigateur ne décide d'aucun montant : prix,
 * frais de livraison et frais de paiement sont recalculés ici, et la commande est refusée si le client n'a pas vu les mêmes.
 *
 * <p>Les lectures (prix, code promo, livraison) se font avant la transaction, qui ne contient que ce qui doit être
 * indivisible : retrouver une commande déjà passée avec la même clé, prendre le numéro, écrire la commande et
 * son événement, la réservation du stock, puis l'utilisation du code promo (toujours dans cet ordre). Un stock pris
 * par une autre commande, ou un code épuisé entre-temps, annule tout (numéro compris) et le client reçoit son panier
 * à jour.
 */
@Service
public class Checkout {

    private static final Logger LOG = LoggerFactory.getLogger(Checkout.class);
    private static final Duration CART_CLEANUP_TIMEOUT = Duration.ofMillis(200);

    private final ShopDirectory directory;
    private final Carts carts;
    private final CartStore cartStore;
    private final Delivery delivery;
    private final OnlinePayments onlinePayments;
    private final Orders orders;
    private final StockReservations stock;
    private final OrderRepository repository;
    private final OrderNumbers numbers;
    private final OrderRateLimiter limiter;
    private final OrderTracking tracking;
    private final PromoPricing promoPricing;
    private final PromoRedemptions redemptions;
    private final BlockedPhones blockedPhones;
    private final TransactionTemplate transaction;
    private final TransactionTemplate readOnly;

    Checkout(
            ShopDirectory directory,
            Carts carts,
            CartStore cartStore,
            Delivery delivery,
            OnlinePayments onlinePayments,
            Orders orders,
            StockReservations stock,
            OrderRepository repository,
            OrderNumbers numbers,
            OrderRateLimiter limiter,
            OrderTracking tracking,
            PromoPricing promoPricing,
            PromoRedemptions redemptions,
            BlockedPhones blockedPhones,
            PlatformTransactionManager transactionManager) {
        this.directory = directory;
        this.carts = carts;
        this.cartStore = cartStore;
        this.delivery = delivery;
        this.onlinePayments = onlinePayments;
        this.orders = orders;
        this.stock = stock;
        this.repository = repository;
        this.numbers = numbers;
        this.limiter = limiter;
        this.tracking = tracking;
        this.promoPricing = promoPricing;
        this.redemptions = redemptions;
        this.blockedPhones = blockedPhones;
        this.transaction = new TransactionTemplate(transactionManager);
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
    }

    /**
     * @param replayed la commande existait déjà : même clé d'idempotence et même contenu
     * @param trackingToken jeton du lien de suivi, en clair, seulement pour une commande qui vient d'être créée ; null
     *     pour un renvoi (la base n'en garde que l'empreinte)
     */
    public record Placement(Order order, boolean replayed, String trackingToken) {

        Placement(Order order, boolean replayed) {
            this(order, replayed, null);
        }
    }

    /**
     * @param accountId compte connecté, pris dans le jeton d'accès et jamais dans le corps ; null pour un invité
     */
    public Placement place(PlaceOrderRequest request, UUID idempotencyKey, UUID accountId) {
        return place(request, idempotencyKey, accountId, null);
    }

    /**
     * @param clientIpHash empreinte de l'adresse IP du client, jointe à l'événement ; null sans adresse
     */
    public Placement place(PlaceOrderRequest request, UUID idempotencyKey, UUID accountId, String clientIpHash) {
        if (idempotencyKey == null) {
            throw OrderRejectedException.of(Reason.KEY_MISSING);
        }
        Input input = Input.read(request);
        UUID shopId = directory
                .publishedShopId(input.shopSlug())
                .orElseThrow(() -> OrderRejectedException.of(Reason.SHOP_NOT_FOUND));
        return ShopContext.run(
                shopId, () -> placeInShop(shopId, request, input, idempotencyKey, accountId, clientIpHash));
    }

    private Placement placeInShop(
            UUID shopId,
            PlaceOrderRequest request,
            Input input,
            UUID idempotencyKey,
            UUID accountId,
            String clientIpHash) {
        String hash = input.hash();
        Optional<Order> existing = placedWith(idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), hash);
        }
        boolean online = request.paymentMethod().isOnline();
        Optional<OnlinePaymentProperties.Terms> terms = online
                ? onlinePayments.terms(shopId).filter(t -> t.methods().contains(request.paymentMethod()))
                : Optional.empty();
        if (online ? terms.isEmpty() : !delivery.currentSettings().isCashOnDeliveryEnabled()) {
            throw OrderRejectedException.of(Reason.PAYMENT_METHOD_UNAVAILABLE);
        }

        PricedCart cart = carts.price(shopId, request.cartId(), input.lines());
        PromoEvaluation promo = promoPricing.evaluate(input.promo(), cart.totalAmount(), cart.currency());
        long discount = promo.isApplied() ? promo.discountAmount() : 0;
        // Les frais de livraison se calculent sur les articles après remise (livraison offerte comprise).
        DeliveryQuote quote = null;
        DeliveryRejectedException refusedDelivery = null;
        PickupPoint point = null;
        try {
            quote = delivery.quote(
                    cart.totalAmount() - discount, input.delivery().area());
            if (quote != null && quote.method() == DeliveryQuote.Method.PICKUP) {
                point = delivery.pickupPoint(input.delivery().pickupPointId()).orElse(null);
            }
        } catch (DeliveryRejectedException e) {
            refusedDelivery = e;
        }
        if (!cart.ready()) {
            PricedCart discounted = cart.withPromo(promo);
            throw OrderRejectedException.cartChanged(quote == null ? discounted : discounted.withDelivery(quote));
        }
        if (refusedDelivery != null) {
            throw refusedDelivery;
        }
        if (promo.isRejected()) {
            throw promoRejected(promo.problem(), cart, input);
        }
        DeliveryQuote fee = quote;
        long price = cart.totalAmount() - discount + fee.feeAmount();
        // Hors des montants acceptés par le prestataire, le moyen de paiement n'est pas proposé.
        OnlineCharge charge = terms.map(t ->
                        t.charge(price).orElseThrow(() -> OrderRejectedException.of(Reason.PAYMENT_METHOD_UNAVAILABLE)))
                .orElse(null);
        long payable = charge == null ? price : charge.payableAmount();
        if (request.expectedPayableAmount() != payable) {
            throw OrderRejectedException.totalChanged(payable);
        }

        Optional<Duration> retryAfter = limiter.acquire(shopId, input.phone());
        if (retryAfter.isPresent()) {
            throw OrderRejectedException.tooMany(retryAfter.get());
        }
        // Après tous les autres contrôles et le compteur d'essais : un numéro bloqué se comporte comme un autre
        // jusqu'au
        // dernier moment, et ne peut pas être sondé à volonté.
        if (blockedPhones.isBlocked(input.phone())) {
            throw OrderRejectedException.of(Reason.UNAVAILABLE);
        }

        var lines = cart.lines().stream()
                .map(line -> new OrderLine(
                        line.productId(),
                        line.variantId(),
                        line.name(),
                        line.variantLabel(),
                        line.quantity(),
                        line.unitPriceAmount()))
                .toList();
        DeliveryAddress address = fee.method() == DeliveryQuote.Method.PICKUP
                ? (point == null ? DeliveryAddress.pickup() : DeliveryAddress.pickup(point))
                : DeliveryAddress.home(
                        fee.area(),
                        input.delivery().district(),
                        input.delivery().landmark(),
                        fee.zoneName(),
                        fee.delay());
        ShopProfile profile = directory.profileOf(shopId).orElse(null);
        var customer = new Customer(accountId, input.phone(), input.name());

        Placement placement;
        try {
            placement = transaction.execute(status -> {
                if (!directory.holdOpen(shopId)) {
                    throw OrderRejectedException.of(Reason.SHOP_NOT_FOUND);
                }
                Optional<Order> concurrent = repository.findByIdempotencyKey(idempotencyKey);
                if (concurrent.isPresent()) {
                    return replay(concurrent.get(), hash);
                }
                String number = numbers.next(shopId);
                Order order = orders.place(new NewOrder(
                        number,
                        request.paymentMethod(),
                        customer,
                        lines,
                        fee.feeAmount(),
                        Currency.getInstance(cart.currency()),
                        address,
                        request.smsMarketingConsent(),
                        idempotencyKey,
                        hash,
                        profile,
                        charge,
                        discount,
                        promo.isApplied() ? promo.code().getCode() : null,
                        clientIpHash,
                        request.smsMarketingConsent() ? request.smsConsentVersion() : null));
                // Seul le paiement en ligne garde le stock un temps limité : le paiement à la livraison, non.
                Duration hold = online ? stock.onlinePaymentHold() : null;
                Instant expiresAt = stock.reserve(
                        order.getId(),
                        lines.stream()
                                .map(l ->
                                        new StockReservations.Line(l.getProductId(), l.getVariantId(), l.getQuantity()))
                                .toList(),
                        hold);
                if (promo.isApplied()) {
                    redemptions.redeem(order.getId(), promo.code().getId(), input.phone(), discount);
                }
                if (online) {
                    orders.awaitPayment(order, expiresAt, profile);
                }
                return new Placement(order, false, tracking.issue(shopId, order.getId()));
            });
        } catch (DataIntegrityViolationException e) {
            // Deux envois simultanés avec la même clé : la contrainte de la base a départagé, on renvoie la gagnante.
            // Relue dans une nouvelle transaction : celle qui a échoué est annulée.
            Optional<Order> winner = placedWith(idempotencyKey);
            if (winner.isEmpty()) {
                throw e;
            }
            return replay(winner.get(), hash);
        } catch (PromoRejectedException e) {
            // Code épuisé, terminé ou plafond du client atteint entre-temps : tout est annulé avec la transaction.
            throw promoRejected(e.problem(), carts.price(shopId, request.cartId(), input.lines()), input);
        } catch (StockUnavailableException e) {
            // La commande, son numéro et les réservations ont été annulés avec la transaction. Le panier est
            // recalculé hors transaction : il montre ce qui reste.
            PricedCart current = carts.price(shopId, request.cartId(), input.lines());
            throw OrderRejectedException.cartChanged(current.withDelivery(fee));
        }
        if (!placement.replayed()) {
            clearCart(shopId, request.cartId());
        }
        return placement;
    }

    /** Refus du code promo : 409 avec le motif et le panier recalculé sans remise, que le client peut valider tel quel. */
    private OrderRejectedException promoRejected(PromoProblem problem, PricedCart cart, Input input) {
        PricedCart undiscounted = cart.withPromo(PromoEvaluation.none());
        return OrderRejectedException.promoRejected(
                problem,
                undiscounted.withDelivery(delivery.quote(
                        undiscounted.totalAmount(), input.delivery().area())));
    }

    /**
     * Commande déjà passée avec cette clé. Toujours dans une transaction : c'est elle qui transmet la boutique à
     * PostgreSQL, et hors transaction la Row-Level Security ne laisse voir aucune commande.
     */
    private Optional<Order> placedWith(UUID idempotencyKey) {
        return readOnly.execute(status -> repository.findByIdempotencyKey(idempotencyKey));
    }

    private static Placement replay(Order order, String hash) {
        if (!hash.equals(order.getRequestHash())) {
            throw OrderRejectedException.of(Reason.KEY_REUSED);
        }
        return new Placement(order, true);
    }

    /** Le panier est vidé une fois la commande enregistrée ; s'il ne l'est pas, il expire seul. */
    private void clearCart(UUID shopId, UUID cartId) {
        try {
            CompletableFuture.runAsync(() -> cartStore.save(shopId, cartId, List.of()))
                    .get(CART_CLEANUP_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            LOG.warn("Panier {} non vidé après la commande : {}", cartId, e.toString());
        }
    }

    /** Ce que le client a saisi, nettoyé et vérifié ; rien n'en est enregistré tel quel. */
    record Input(
            String shopSlug,
            String name,
            String phone,
            Address delivery,
            List<CartLine> lines,
            String promo,
            PlaceOrderRequest request) {

        record Address(
                DeliveryQuote.Method method, String area, String district, String landmark, UUID pickupPointId) {}

        static Input read(PlaceOrderRequest request) {
            List<String> invalid = new ArrayList<>();
            String name = text(request.customer().name());
            if (name == null || name.length() < 2 || name.length() > 80) {
                invalid.add("customer.name");
            }
            String phone = CustomerPhones.normalize(request.customer().phone()).orElse(null);
            if (phone == null) {
                invalid.add("customer.phone");
            }
            var raw = request.delivery();
            boolean home = raw.method() == DeliveryQuote.Method.HOME;
            String area = home ? text(raw.area()) : null;
            String district = home ? text(raw.district()) : null;
            String landmark = home ? text(raw.landmark()) : null;
            if (home && area == null) {
                invalid.add("delivery.area");
            }
            if (home && (district == null || district.length() > 80)) {
                invalid.add("delivery.district");
            }
            if (landmark != null && landmark.length() > 200) {
                invalid.add("delivery.landmark");
            }
            List<CartLine> lines = List.of();
            try {
                lines = Carts.normalize(request.lines().stream()
                        .map(l -> new CartLine(l.productId(), l.variantId(), l.quantity(), l.seenPriceAmount()))
                        .toList());
            } catch (Carts.InvalidCartException e) {
                invalid.add("lines");
            }
            if (lines.isEmpty() && !invalid.contains("lines")) {
                invalid.add("lines");
            }
            if (!invalid.isEmpty()) {
                throw OrderRejectedException.invalid(invalid);
            }
            return new Input(
                    request.shopSlug().strip().toLowerCase(java.util.Locale.ROOT),
                    name,
                    phone,
                    new Address(raw.method(), area, district, landmark, home ? null : raw.pickupPointId()),
                    lines,
                    PromoPricing.normalize(request.promoCode()).orElse(null),
                    request);
        }

        /** Retire les caractères de contrôle et les espaces autour ; null s'il ne reste rien. */
        private static String text(String value) {
            if (value == null) {
                return null;
            }
            String cleaned = value.replaceAll("\\p{Cntrl}", "").strip();
            return cleaned.isEmpty() ? null : cleaned;
        }

        /**
         * Empreinte du contenu de la demande, sans le compte connecté : un renvoi en invité après un jeton refusé
         * garde la même empreinte.
         */
        String hash() {
            var canonical = new StringBuilder();
            part(canonical, shopSlug);
            part(canonical, request.cartId());
            for (CartLine line : lines) {
                part(canonical, line.productId());
                part(canonical, line.variantId());
                part(canonical, line.quantity());
                part(canonical, line.seenPriceAmount());
            }
            part(canonical, name);
            part(canonical, phone);
            part(canonical, delivery.method());
            part(canonical, delivery.area());
            part(canonical, delivery.district());
            part(canonical, delivery.landmark());
            part(canonical, request.paymentMethod());
            part(canonical, request.expectedPayableAmount());
            part(canonical, request.smsMarketingConsent());
            if (delivery.pickupPointId() != null) {
                // Même règle que le code promo : l'empreinte d'une commande sans point reste celle d'avant.
                part(canonical, "pickup-point");
                part(canonical, delivery.pickupPointId());
            }
            if (promo != null) {
                // Seulement avec un code : l'empreinte d'une commande sans code reste celle d'avant les codes promo.
                part(canonical, "promo");
                part(canonical, promo);
            }
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256")
                        .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
                return HexFormat.of().formatHex(digest);
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }
        }

        private static void part(StringBuilder canonical, Object value) {
            canonical.append(value).append('\u0000');
        }
    }
}
