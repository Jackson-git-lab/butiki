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
 * Consomme {@code commerce.shop.purge-announced} : prévient le propriétaire d'une boutique fermée de la date d'effacement,
 * pour qu'il exporte ce qu'il doit garder. Le contact vient de l'événement et n'est pas enregistré.
 */
class PurgeAnnouncedConsumer extends OrderEventConsumer {

    private static final String QUEUE = RabbitTopology.SHOP_PURGE_QUEUE;

    private final MerchantPaymentMessages messages;
    private final String settingsUrl;

    PurgeAnnouncedConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            MerchantPaymentMessages messages,
            String settingsUrl,
            NotificationsMetrics metrics) {
        super(QUEUE, json, transactions, processedEvents, metrics);
        this.messages = messages;
        this.settingsUrl = settingsUrl;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        consume(message);
    }

    @Override
    boolean handles(String type) {
        return RabbitTopology.PURGE_ANNOUNCED_KEY.equals(type);
    }

    @Override
    Runnable prepare(EventEnvelope event) {
        JsonNode data = event.data();
        String shopName = required(data, "shopName");
        String country = required(data, "shopCountry");
        Instant purgeAt = instant(data);
        JsonNode merchant = data.path("merchant");
        var contact = new MerchantContacts.Contact(required(merchant, "phone"), optional(merchant, "email"), country);
        return () -> {
            String date = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
                    .withLocale(Locale.forLanguageTag(Countries.languageOf(country, contact.phone())))
                    .withZone(ZoneOffset.UTC)
                    .format(purgeAt);
            messages.send(
                    event,
                    "merchant-shop-purge",
                    contact,
                    Map.of("shopName", shopName, "date", date, "settingsUrl", settingsUrl),
                    true);
        };
    }

    private static Instant instant(JsonNode data) {
        try {
            return Instant.parse(required(data, "purgeAt"));
        } catch (DateTimeParseException e) {
            throw new InvalidEventException("purgeAt invalide", e);
        }
    }
}
