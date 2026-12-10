package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Clock;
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
 */
@Service
public class Orders {

    static final String ORDER_CREATED = "commerce.order.created";
    static final String ORDER_PAID = "commerce.order.paid";
    static final String ORDER_CANCELLED = "commerce.order.cancelled";

    private final OrderRepository orders;
    private final OutboxEventRepository outbox;
    private final Clock clock;

    Orders(OrderRepository orders, OutboxEventRepository outbox, Clock clock) {
        this.orders = orders;
        this.outbox = outbox;
        this.clock = clock;
    }

    @Transactional
    public Order place(NewOrder request) {
        Order order = new Order(
                ShopContext.require(),
                request.number(),
                request.paymentMethod(),
                request.customer(),
                request.lines(),
                request.deliveryAmount(),
                clock.instant());
        orders.save(order);
        publish(order, ORDER_CREATED, created(order));
        return order;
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
        if (target == OrderStatus.PAID) {
            publish(order, ORDER_PAID, paid(order));
        }
        return order;
    }

    @Transactional
    public Order cancel(UUID orderId, CancellationReason reason, Actor actor) {
        Order order = get(orderId);
        order.changeStatus(OrderStatus.CANCELLED, actor, reason.name(), clock.instant());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", order.getId().toString());
        data.put("reason", reason.name());
        publish(order, ORDER_CANCELLED, data);
        return order;
    }

    private void publish(Order order, String type, Map<String, Object> data) {
        outbox.save(new OutboxEvent(order.getShopId(), type, 1, data, clock.instant()));
    }

    private static Map<String, Object> created(Order order) {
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
        data.put("currency", order.getCurrency());
        data.put("paymentMethod", order.getPaymentMethod().name());
        data.put("customer", buyer);
        return data;
    }

    private static Map<String, Object> paid(Order order) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", order.getId().toString());
        data.put("orderNumber", order.getNumber());
        data.put("totalAmount", order.getTotalAmount());
        data.put("currency", order.getCurrency());
        return data;
    }
}
