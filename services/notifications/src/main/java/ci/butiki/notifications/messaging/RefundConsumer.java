package ci.butiki.notifications.messaging;

import ci.butiki.notifications.Countries;
import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.MerchantContacts;
import ci.butiki.notifications.contact.OrderContacts;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme les remboursements par transfert. Fait : le payeur reçoit un SMS avec le prix rendu (sans les frais
 * d'encaissement). Bloqué parce que le reversement est déjà parti : le commerçant doit rembourser lui-même puis le
 * déclarer. Les autres blocages n'ont pas de message. Les contacts viennent de {@code commerce.order.created} : si la
 * commande n'est pas encore connue, l'événement est réessayé puis part en file morte.
 */
class RefundConsumer extends OrderEventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(RefundConsumer.class);

    private static final String QUEUE = RabbitTopology.REFUND_QUEUE;
    private static final String COMPLETED = "payments.refund.completed";
    private static final String PAYOUT_ALREADY_SENT = "PAYOUT_ALREADY_SENT";

    private final MerchantContacts merchants;
    private final OrderContacts orders;
    private final OrderMessages orderMessages;
    private final MerchantPaymentMessages merchantMessages;
    private final String ordersUrl;

    RefundConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            OrderContacts orders,
            OrderMessages orderMessages,
            MerchantPaymentMessages merchantMessages,
            String ordersUrl,
            NotificationsMetrics metrics) {
        super(QUEUE, json, transactions, processedEvents, metrics);
        this.merchants = merchants;
        this.orders = orders;
        this.orderMessages = orderMessages;
        this.merchantMessages = merchantMessages;
        this.ordersUrl = ordersUrl;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        consume(message);
    }

    @Override
    boolean handles(String type) {
        return List.of(RabbitTopology.REFUND_KEYS).contains(type);
    }

    @Override
    Runnable prepare(EventEnvelope event) {
        JsonNode data = event.data();
        UUID orderId = orderId(data);
        String orderNumber = required(data, "orderNumber");
        long amount = amount(data, "amount");
        String currency = required(data, "currency");
        if (COMPLETED.equals(event.type())) {
            return () -> payerRefunded(event, orderId, orderNumber, amount, currency);
        }
        if (!PAYOUT_ALREADY_SENT.equals(required(data, "reason"))) {
            return () -> LOG.info("Événement {} : blocage sans message", event.id());
        }
        return () -> merchantToRefund(event, orderId, orderNumber, amount, currency);
    }

    private void payerRefunded(EventEnvelope event, UUID orderId, String orderNumber, long amount, String currency) {
        OrderContacts.Contact contact = orders.find(event.shopId(), orderId)
                .orElseThrow(
                        () -> new IllegalStateException("Contact de la commande " + orderId + " pas encore connu"));
        if (contact.erased()) {
            LOG.info("Événement {} : client effacé, pas de message", event.id());
            return;
        }
        if (contact.phone() == null) {
            LOG.warn("Événement {} : payeur sans numéro, pas de message", event.id());
            return;
        }
        Map<String, String> vars = new HashMap<>();
        vars.put("shopName", Objects.requireNonNullElse(contact.shopName(), "Butiki"));
        vars.put("orderNumber", orderNumber);
        vars.put("total", OrderMessages.total(amount, currency, contact.locale()));
        orderMessages.sms(event, "order-refunded", OrderMessages.CUSTOMER, contact.locale(), contact.phone(), vars);
    }

    private void merchantToRefund(EventEnvelope event, UUID orderId, String orderNumber, long amount, String currency) {
        Optional<MerchantContacts.Contact> contact = merchants.find(event.shopId());
        if (contact.isEmpty()) {
            if (orders.find(event.shopId(), orderId).isEmpty()) {
                throw new IllegalStateException("Commande " + orderId + " pas encore connue");
            }
            LOG.warn("Événement {} : commerçant sans contact, pas de message", event.id());
            return;
        }
        String locale =
                Countries.languageOf(contact.get().shopCountry(), contact.get().phone());
        Map<String, String> vars = Map.of(
                "orderNumber", orderNumber,
                "total", OrderMessages.total(amount, currency, locale),
                "ordersUrl", ordersUrl);
        merchantMessages.send(event, "merchant-refund-blocked", contact.get(), vars, true);
    }
}
