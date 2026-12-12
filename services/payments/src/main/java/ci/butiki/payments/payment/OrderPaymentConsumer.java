package ci.butiki.payments.payment;

import ci.butiki.messaging.ProcessedEvents;
import ci.butiki.payments.account.MerchantKeys;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.order.awaiting-payment} : enregistre le premier essai, puis demande le paiement à Jèko. Un
 * message inutilisable, ou dont les montants sortent des limites, part tout de suite en file morte.
 */
class OrderPaymentConsumer {

    private static final Pattern HOST = Pattern.compile("[a-z0-9-]+(\\.[a-z0-9-]+)+");

    private final JsonMapper json;
    private final ProcessedEvents processed;
    private final TransactionTemplate transactions;
    private final PaymentStore store;
    private final Payments payments;
    private final MerchantKeys merchants;
    private final PaymentProperties properties;

    OrderPaymentConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            PaymentStore store,
            Payments payments,
            MerchantKeys merchants,
            PaymentProperties properties) {
        this.json = json;
        this.processed = processed;
        this.transactions = transactions;
        this.store = store;
        this.payments = payments;
        this.merchants = merchants;
        this.properties = properties;
    }

    @RabbitListener(queues = OrderPaymentMessaging.QUEUE)
    void onMessage(Message message) {
        UUID eventId;
        Payment payment;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!OrderPaymentMessaging.KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            eventId = UUID.fromString(event.path("id").asString(""));
            payment = read(UUID.fromString(event.path("shopId").asString("")), event.path("data"));
        } catch (JacksonException | IllegalArgumentException | DateTimeParseException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        check(payment);
        Boolean added = transactions.execute(
                tx -> processed.markProcessed(OrderPaymentMessaging.QUEUE, eventId) && store.insert(payment));
        if (Boolean.TRUE.equals(added)) {
            payments.process(payment.shopId, payment.id);
        }
    }

    private Payment read(UUID shopId, JsonNode data) {
        Payment payment =
                Payment.attempt(shopId, UUID.fromString(data.path("orderId").asString("")), 1);
        payment.orderNumber = data.path("orderNumber").asString("");
        payment.currency = data.path("currency").asString("");
        payment.merchantAmount = number(data, "merchantAmount");
        payment.feeAmount = number(data, "feeAmount");
        payment.grossAmount = number(data, "grossAmount");
        payment.collectionRateBps = Math.toIntExact(number(data, "collectionRateBps"));
        payment.payoutRateBps = Math.toIntExact(number(data, "payoutRateBps"));
        payment.shopHost = data.path("shopHost").asString("");
        payment.expiresAt = Instant.parse(data.path("expiresAt").asString(""));
        payment.deadlineAt = payment.expiresAt.minus(properties.request().deadlineMargin());
        if (!"WAVE".equals(data.path("method").asString(""))
                || payment.orderNumber.isBlank()
                || !HOST.matcher(payment.shopHost).matches()) {
            throw new IllegalArgumentException("Moyen de paiement, numéro de commande ou domaine invalide");
        }
        return payment;
    }

    private static long number(JsonNode data, String field) {
        JsonNode value = data.path(field);
        if (!value.isIntegralNumber() || value.asLong() < 0) {
            throw new IllegalArgumentException("Entier positif attendu : " + field);
        }
        return value.asLong();
    }

    /** Commerce calcule les frais ; Paiements vérifie seulement qu'ils restent dans les limites du pays. */
    private void check(Payment payment) {
        var merchant = merchants
                .find(payment.shopId)
                .orElseThrow(() -> new AmqpRejectAndDontRequeueException(
                        "Commande à payer d'une boutique sans compte : " + payment.shopId));
        var limits = properties.online().get(merchant.country());
        if (limits == null
                || !limits.currency().equals(payment.currency)
                || payment.grossAmount <= 0
                || payment.grossAmount < payment.merchantAmount
                || payment.grossAmount - payment.merchantAmount != payment.feeAmount
                || payment.collectionRateBps > limits.maxCollectionRateBps()
                || payment.payoutRateBps > limits.maxPayoutRateBps()) {
            throw new AmqpRejectAndDontRequeueException("Montants ou taux refusés pour la commande " + payment.orderId);
        }
    }
}
