package ci.butiki.notifications.messaging;

import ci.butiki.notifications.Countries;
import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.MerchantContacts;
import ci.butiki.notifications.contact.OrderContacts;
import java.util.List;
import java.util.Map;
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
 * Consomme les reversements faits ou bloqués et prévient le commerçant. Son contact vient de
 * {@code commerce.order.created} : si la commande n'est pas encore connue, l'événement est réessayé puis part en file
 * morte.
 */
class PayoutConsumer extends OrderEventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(PayoutConsumer.class);

    private static final String QUEUE = RabbitTopology.PAYOUT_QUEUE;
    private static final String COMPLETED = "payments.payout.completed";

    private final MerchantContacts merchants;
    private final OrderContacts orders;
    private final MerchantPaymentMessages messages;
    private final String paymentsUrl;

    PayoutConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            OrderContacts orders,
            MerchantPaymentMessages messages,
            String paymentsUrl,
            NotificationsMetrics metrics) {
        super(QUEUE, json, transactions, processedEvents, metrics);
        this.merchants = merchants;
        this.orders = orders;
        this.messages = messages;
        this.paymentsUrl = paymentsUrl;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        consume(message);
    }

    @Override
    boolean handles(String type) {
        return List.of(RabbitTopology.PAYOUT_KEYS).contains(type);
    }

    @Override
    Runnable prepare(EventEnvelope event) {
        JsonNode data = event.data();
        UUID orderId = orderId(data);
        String orderNumber = required(data, "orderNumber");
        long amount = amount(data, "amount");
        String currency = required(data, "currency");
        boolean completed = COMPLETED.equals(event.type());
        // Sort du transfert incertain : l'équipe vérifie, le commerçant n'a rien à faire.
        String template = completed
                ? "merchant-payout-completed"
                : "REVIEW_REQUIRED".equals(required(data, "reason"))
                        ? "merchant-payout-review"
                        : "merchant-payout-blocked";
        return () -> {
            Optional<MerchantContacts.Contact> contact = merchants.find(event.shopId());
            if (contact.isEmpty()) {
                if (orders.find(event.shopId(), orderId).isEmpty()) {
                    throw new IllegalStateException("Commande " + orderId + " pas encore connue");
                }
                LOG.warn("Événement {} : commerçant sans contact, pas de message", event.id());
                return;
            }
            String locale = Countries.languageOf(
                    contact.get().shopCountry(), contact.get().phone());
            Map<String, String> vars = Map.of(
                    "orderNumber",
                    orderNumber,
                    "total",
                    OrderMessages.total(amount, currency, locale),
                    "paymentsUrl",
                    paymentsUrl);
            messages.send(event, template, contact.get(), vars, !completed);
        };
    }
}
