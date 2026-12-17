package ci.butiki.commerce.orders;

import ci.butiki.commerce.catalog.StockUnavailableException;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.messaging.ProcessedEvents;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code payments.payment.confirmed} et {@code failed}. Un événement n'est appliqué qu'une fois ; un message
 * inutilisable, ou qui ne correspond à aucune commande, part en file morte.
 */
class PaymentResultConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(PaymentResultConsumer.class);

    private final JsonMapper json;
    private final ProcessedEvents processed;
    private final TransactionOperations transactions;
    private final Orders orders;

    PaymentResultConsumer(
            JsonMapper json, ProcessedEvents processed, TransactionOperations transactions, Orders orders) {
        this.json = json;
        this.processed = processed;
        this.transactions = transactions;
        this.orders = orders;
    }

    @RabbitListener(queues = PaymentResultMessaging.QUEUE)
    void onMessage(Message message) {
        UUID eventId;
        UUID shopId;
        ConfirmedPayment payment;
        try {
            JsonNode event = json.readTree(message.getBody());
            String type = event.path("type").asString("");
            JsonNode data = event.path("data");
            if (event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Version d'événement inattendue");
            }
            if (PaymentResultMessaging.FAILED.equals(type)
                    && "SUBSCRIPTION".equals(data.path("purpose").asString(""))) {
                // L'orderId est une échéance d'abonnement : l'échec ne concerne aucune commande.
                return;
            }
            if (PaymentResultMessaging.FAILED.equals(type)) {
                // Pour information : le client peut réessayer, seule l'expiration annule la commande.
                LOG.info(
                        "Essai de paiement échoué pour la commande {} : {}",
                        UUID.fromString(data.path("orderId").asString("")),
                        data.path("reason").asString(""));
                return;
            }
            if (!PaymentResultMessaging.CONFIRMED.equals(type)) {
                throw new AmqpRejectAndDontRequeueException("Type d'événement inattendu");
            }
            if ("SUBSCRIPTION".equals(data.path("purpose").asString(""))) {
                return;
            }
            eventId = UUID.fromString(event.path("id").asString(""));
            shopId = UUID.fromString(event.path("shopId").asString(""));
            payment = read(data);
        } catch (JacksonException | IllegalArgumentException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        try {
            apply(shopId, eventId, payment);
        } catch (NoSuchElementException | IllegalArgumentException e) {
            throw new AmqpRejectAndDontRequeueException("Paiement inapplicable : " + e.getMessage(), e);
        }
    }

    private void apply(UUID shopId, UUID eventId, ConfirmedPayment payment) {
        ShopContext.run(shopId, () -> {
            try {
                settle(eventId, payment, true);
            } catch (StockUnavailableException e) {
                // La tentative de reprise est annulée en entier ; le refus s'écrit dans une nouvelle transaction.
                settle(eventId, payment, false);
            }
            return null;
        });
    }

    private void settle(UUID eventId, ConfirmedPayment payment, boolean retake) {
        transactions.executeWithoutResult(tx -> {
            if (processed.markProcessed(PaymentResultMessaging.QUEUE, eventId)) {
                orders.confirmPayment(payment, retake);
            }
        });
    }

    private static ConfirmedPayment read(JsonNode data) {
        JsonNode amount = data.path("amount");
        if (!amount.isIntegralNumber()) {
            throw new IllegalArgumentException("Montant entier attendu");
        }
        return new ConfirmedPayment(
                UUID.fromString(data.path("paymentId").asString("")),
                UUID.fromString(data.path("orderId").asString("")),
                amount.asLong(),
                data.path("currency").asString(""),
                data.path("late").asBoolean(false));
    }
}
