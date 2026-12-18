package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.messaging.ProcessedEvents;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code payments.payment.confirmed} pour les abonnements. Les paiements de commandes et les échecs (l'échéance
 * reste ouverte, le commerçant peut réessayer) sont accusés sans effet. Un événement n'est appliqué qu'une fois ; un
 * message inutilisable, ou qui ne correspond à aucune échéance, part en file morte.
 */
class SubscriptionPaymentConsumer {

    private final JsonMapper json;
    private final ProcessedEvents processed;
    private final TransactionOperations transactions;
    private final SubscriptionPayments payments;

    SubscriptionPaymentConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionOperations transactions,
            SubscriptionPayments payments) {
        this.json = json;
        this.processed = processed;
        this.transactions = transactions;
        this.payments = payments;
    }

    @RabbitListener(queues = SubscriptionPaymentMessaging.QUEUE)
    void onMessage(Message message) {
        UUID eventId;
        SubscriptionPayments.Settlement settlement;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Version d'événement inattendue");
            }
            JsonNode data = event.path("data");
            if (!SubscriptionPaymentMessaging.CONFIRMED.equals(
                            event.path("type").asString(""))
                    || !"SUBSCRIPTION".equals(data.path("purpose").asString(""))) {
                return;
            }
            eventId = UUID.fromString(event.path("id").asString(""));
            JsonNode amount = data.path("amount");
            if (!amount.isIntegralNumber()) {
                throw new IllegalArgumentException("Montant entier attendu");
            }
            settlement = new SubscriptionPayments.Settlement(
                    UUID.fromString(event.path("shopId").asString("")),
                    UUID.fromString(data.path("orderId").asString("")),
                    UUID.fromString(data.path("paymentId").asString("")),
                    amount.asLong(),
                    data.path("currency").asString(""),
                    Instant.parse(event.path("occurredAt").asString("")));
        } catch (JacksonException | IllegalArgumentException | DateTimeParseException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        try {
            ShopContext.run(settlement.shopId(), () -> {
                transactions.executeWithoutResult(tx -> {
                    if (processed.markProcessed(SubscriptionPaymentMessaging.QUEUE, eventId)) {
                        payments.settle(settlement);
                    }
                });
            });
        } catch (NoSuchElementException | IllegalArgumentException e) {
            throw new AmqpRejectAndDontRequeueException("Paiement inapplicable : " + e.getMessage(), e);
        }
    }
}
