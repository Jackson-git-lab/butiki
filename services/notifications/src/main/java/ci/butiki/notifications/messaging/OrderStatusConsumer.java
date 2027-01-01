package ci.butiki.notifications.messaging;

import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.OrderContacts;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme les changements de statut d'une commande et prévient le client. Le contact vient de
 * {@code commerce.order.created}, lu dans une autre file : s'il n'est pas encore là, l'événement est réessayé puis
 * part en file morte, d'où on peut le rejouer.
 *
 * <p>En mode économe, seule l'expédition ou l'annulation est annoncée, et une seule fois par commande : après
 * l'accusé de réception, le client reçoit au plus un autre SMS.
 */
class OrderStatusConsumer extends OrderEventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(OrderStatusConsumer.class);

    private static final String QUEUE = RabbitTopology.ORDER_STATUS_QUEUE;
    private static final String PREFIX = "commerce.order.";
    private static final int MAX_PICKUP_NAME = 24;

    private final OrderContacts contacts;
    private final OrderMessages messages;
    private final boolean reducedSms;

    OrderStatusConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            OrderContacts contacts,
            OrderMessages messages,
            boolean reducedSms,
            NotificationsMetrics metrics) {
        super(QUEUE, json, transactions, processedEvents, metrics);
        this.contacts = contacts;
        this.messages = messages;
        this.reducedSms = reducedSms;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        consume(message);
    }

    @Override
    boolean handles(String type) {
        return List.of(RabbitTopology.ORDER_STATUS_KEYS).contains(type);
    }

    @Override
    Runnable prepare(EventEnvelope event) {
        JsonNode data = event.data();
        UUID orderId = orderId(data);
        String status = event.type().substring(PREFIX.length());
        String reason = "cancelled".equals(status) ? required(data, "reason") : null;
        Long amount = "paid".equals(status) ? amount(data, "totalAmount") : null;
        String currency = "paid".equals(status) ? required(data, "currency") : null;
        return () -> {
            if (reducedSms && !"shipped".equals(status) && !"cancelled".equals(status)) {
                return;
            }
            OrderContacts.Contact contact = contacts.find(event.shopId(), orderId)
                    .orElseThrow(
                            () -> new IllegalStateException("Contact de la commande " + orderId + " pas encore connu"));
            if (contact.erased()) {
                return;
            }
            if (contact.shopSlug() == null || contact.orderNumber() == null) {
                LOG.warn("Événement {} : contact incomplet pour la commande {}, pas de message", event.id(), orderId);
                return;
            }
            if (reducedSms && !contacts.claimFollowUp(event.shopId(), orderId)) {
                return;
            }
            Map<String, String> vars = new HashMap<>();
            vars.put("shopName", Objects.requireNonNullElse(contact.shopName(), "Butiki"));
            vars.put("orderNumber", contact.orderNumber());
            vars.put("shopId", event.shopId().toString());
            vars.put("orderId", orderId.toString());
            vars.put("shopSlug", contact.shopSlug());
            if (amount != null) {
                vars.put("total", OrderMessages.total(amount, currency, contact.locale()));
            }
            String template = template(status, reason, "PICKUP".equals(contact.deliveryMethod()));
            if ("order-ready".equals(template) && contact.pickupName() != null) {
                template = "order-ready-point";
                vars.put("pickupName", shortened(contact.pickupName()));
            }
            messages.sms(event, template, OrderMessages.CUSTOMER, contact.locale(), contact.phone(), vars);
        };
    }

    /** Le nom du point est tronqué pour que le SMS garde sa longueur. */
    static String shortened(String pickupName) {
        return pickupName.length() <= MAX_PICKUP_NAME
                ? pickupName
                : pickupName.substring(0, MAX_PICKUP_NAME - 3).stripTrailing() + "...";
    }

    /** Une commande à retirer en boutique n'est ni « en route » ni « livrée ». */
    static String template(String status, String reason, boolean pickup) {
        return switch (status) {
            case "shipped" -> pickup ? "order-ready" : "order-shipped";
            case "delivered" -> pickup ? "order-collected" : "order-delivered";
            case "cancelled" -> reason.startsWith("PAYMENT_") ? "order-payment-failed" : "order-cancelled";
            default -> "order-" + status;
        };
    }
}
