package ci.butiki.notifications.messaging;

import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.MerchantContacts;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.shop.payment-ready} : annonce au commerçant que ses clients peuvent payer en ligne. La
 * boutique peut n'avoir encore aucune commande : le contact vient alors de l'événement.
 */
class PaymentReadyConsumer extends OrderEventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(PaymentReadyConsumer.class);

    private static final String QUEUE = RabbitTopology.PAYMENT_READY_QUEUE;

    private final MerchantContacts merchants;
    private final MerchantPaymentMessages messages;

    PaymentReadyConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            MerchantPaymentMessages messages,
            NotificationsMetrics metrics) {
        super(QUEUE, json, transactions, processedEvents, metrics);
        this.merchants = merchants;
        this.messages = messages;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        consume(message);
    }

    @Override
    boolean handles(String type) {
        return RabbitTopology.PAYMENT_READY_KEY.equals(type);
    }

    @Override
    Runnable prepare(EventEnvelope event) {
        JsonNode data = event.data();
        String country = required(data, "shopCountry");
        String phone = optional(data.path("merchant"), "phone");
        String email = optional(data.path("merchant"), "email");
        return () -> {
            Optional<MerchantContacts.Contact> known = merchants.find(event.shopId());
            var contact = new MerchantContacts.Contact(
                    phone != null
                            ? phone
                            : known.map(MerchantContacts.Contact::phone).orElse(null),
                    email != null
                            ? email
                            : known.map(MerchantContacts.Contact::email).orElse(null),
                    country);
            if (contact.phone() == null && contact.email() == null) {
                LOG.warn("Événement {} : commerçant sans contact, pas de message", event.id());
                return;
            }
            messages.send(event, "merchant-payment-ready", contact, Map.of(), true);
        };
    }
}
