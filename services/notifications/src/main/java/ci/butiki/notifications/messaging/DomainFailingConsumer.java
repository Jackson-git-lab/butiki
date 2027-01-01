package ci.butiki.notifications.messaging;

import ci.butiki.notifications.Countries;
import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.MerchantContacts;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.Map;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.shop.domain-failing} : prévient le propriétaire que son domaine ne passe plus le contrôle
 * DNS, avant sa désactivation. Le contact vient de l'événement et n'est pas enregistré.
 */
class DomainFailingConsumer extends OrderEventConsumer {

    private static final String QUEUE = RabbitTopology.SHOP_DOMAIN_QUEUE;

    private final MerchantPaymentMessages messages;

    DomainFailingConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            MerchantPaymentMessages messages,
            NotificationsMetrics metrics) {
        super(QUEUE, json, transactions, processedEvents, metrics);
        this.messages = messages;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        consume(message);
    }

    @Override
    boolean handles(String type) {
        return RabbitTopology.DOMAIN_FAILING_KEY.equals(type);
    }

    @Override
    Runnable prepare(EventEnvelope event) {
        JsonNode data = event.data();
        String shopName = required(data, "shopName");
        String country = required(data, "shopCountry");
        String host = required(data, "host");
        Instant disabledFrom = instant(data);
        JsonNode merchant = data.path("merchant");
        var contact = new MerchantContacts.Contact(required(merchant, "phone"), optional(merchant, "email"), country);
        return () -> {
            String date = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
                    .withLocale(Locale.forLanguageTag(Countries.languageOf(country, contact.phone())))
                    .withZone(ZoneOffset.UTC)
                    .format(disabledFrom);
            messages.send(
                    event,
                    "merchant-domain-failing",
                    contact,
                    Map.of("shopName", shopName, "host", host, "date", date),
                    true);
        };
    }

    private static Instant instant(JsonNode data) {
        try {
            return Instant.parse(required(data, "disabledFrom"));
        } catch (DateTimeParseException e) {
            throw new InvalidEventException("disabledFrom invalide", e);
        }
    }
}
