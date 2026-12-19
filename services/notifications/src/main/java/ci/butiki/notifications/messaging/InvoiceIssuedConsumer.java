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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.subscription.invoice-issued} : prévient le commerçant par e-mail que sa facture est
 * disponible (numéro, montant, période). Jamais de SMS, jamais de lien vers le PDF : le lien mène à l'écran des offres.
 * Le contact vient de l'événement, à défaut du dernier contact connu de la boutique.
 */
class InvoiceIssuedConsumer extends OrderEventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(InvoiceIssuedConsumer.class);

    private static final String QUEUE = RabbitTopology.SUBSCRIPTION_QUEUE;

    private final MerchantContacts merchants;
    private final OrderMessages messages;
    private final String offersUrl;

    InvoiceIssuedConsumer(
            JsonMapper json,
            TransactionOperations transactions,
            ProcessedEvents processedEvents,
            MerchantContacts merchants,
            OrderMessages messages,
            String offersUrl,
            NotificationsMetrics metrics) {
        super(QUEUE, json, transactions, processedEvents, metrics);
        this.merchants = merchants;
        this.messages = messages;
        this.offersUrl = offersUrl;
    }

    @RabbitListener(queues = QUEUE)
    void onMessage(Message message) {
        consume(message);
    }

    @Override
    boolean handles(String type) {
        return RabbitTopology.INVOICE_ISSUED_KEY.equals(type);
    }

    @Override
    Runnable prepare(EventEnvelope event) {
        JsonNode data = event.data();
        String number = required(data, "number");
        String shopName = required(data, "shopName");
        String country = required(data, "country");
        String currency = required(data, "currency");
        long amount = amount(data, "totalAmount");
        Instant start = instant(data, "periodStart");
        Instant end = instant(data, "periodEnd");
        String email = optional(data.path("merchant"), "email");
        String phone = optional(data.path("merchant"), "phone");
        return () -> {
            var known = merchants.find(event.shopId());
            String address = email != null
                    ? email
                    : known.map(MerchantContacts.Contact::email).orElse(null);
            if (address == null) {
                LOG.info("Événement {} : commerçant sans adresse e-mail, pas de message", event.id());
                return;
            }
            String locale = Countries.languageOf(country, phone);
            Locale format = Locale.forLanguageTag(locale);
            DateTimeFormatter date = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
                    .withLocale(format)
                    .withZone(ZoneOffset.UTC);
            Map<String, String> vars = Map.of(
                    "number",
                    number,
                    "shopName",
                    shopName,
                    "total",
                    OrderMessages.total(amount, currency, locale),
                    "periodStart",
                    date.format(start),
                    "periodEnd",
                    date.format(end),
                    "offersUrl",
                    offersUrl);
            messages.email(event, "merchant-invoice-issued", OrderMessages.MERCHANT, locale, address, vars);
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
