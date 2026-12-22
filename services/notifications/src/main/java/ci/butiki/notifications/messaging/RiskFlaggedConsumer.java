package ci.butiki.notifications.messaging;

import ci.butiki.notifications.Countries;
import ci.butiki.notifications.NotificationsMetrics;
import ci.butiki.notifications.contact.MerchantContacts;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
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
 * Consomme {@code payments.risk.flagged} : prévient le commerçant par e-mail qu'un contrôle est en cours, et que ses
 * reversements sont retenus le cas échéant. Jamais de SMS : le message n'appelle aucune action. L'événement n'est
 * publié qu'hors mode observation ; le dédoublonnage est celui de l'identifiant d'événement.
 */
class RiskFlaggedConsumer extends OrderEventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(RiskFlaggedConsumer.class);

    private static final String QUEUE = RabbitTopology.RISK_QUEUE;
    private static final List<String> LEVELS = List.of("MERCHANT", "REVIEW");

    private final MerchantContacts merchants;
    private final OrderMessages messages;
    private final String paymentsUrl;

    RiskFlaggedConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            OrderMessages messages,
            String paymentsUrl,
            NotificationsMetrics metrics) {
        super(QUEUE, json, transactions, processedEvents, metrics);
        this.merchants = merchants;
        this.messages = messages;
        this.paymentsUrl = paymentsUrl;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        consume(message);
    }

    @Override
    boolean handles(String type) {
        return RabbitTopology.RISK_FLAGGED_KEY.equals(type);
    }

    @Override
    Runnable prepare(EventEnvelope event) {
        JsonNode data = event.data();
        if (!LEVELS.contains(required(data, "level"))) {
            throw new InvalidEventException("level invalide");
        }
        boolean held = data.path("held").asBoolean(false);
        Instant holdUntil = held ? instant(data, "holdUntil") : null;
        return () -> {
            Optional<MerchantContacts.Contact> contact = merchants.find(event.shopId());
            if (contact.isEmpty() || contact.get().email() == null) {
                LOG.info("Événement {} : commerçant sans adresse e-mail, pas de message", event.id());
                return;
            }
            String locale = Countries.languageOf(
                    contact.get().shopCountry(), contact.get().phone());
            if (holdUntil == null) {
                messages.email(
                        event,
                        "merchant-risk-notice",
                        OrderMessages.MERCHANT,
                        locale,
                        contact.get().email(),
                        Map.of("paymentsUrl", paymentsUrl));
                return;
            }
            DateTimeFormatter date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                    .withLocale(Locale.forLanguageTag(locale))
                    .withZone(ZoneOffset.UTC);
            messages.email(
                    event,
                    "merchant-risk-held",
                    OrderMessages.MERCHANT,
                    locale,
                    contact.get().email(),
                    Map.of("holdUntil", date.format(holdUntil), "paymentsUrl", paymentsUrl));
        };
    }

    private static Instant instant(JsonNode data, String field) {
        try {
            return Instant.parse(required(data, field));
        } catch (DateTimeParseException e) {
            throw new InvalidEventException(field + " invalide", e);
        }
    }
}
