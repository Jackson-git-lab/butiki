package ci.butiki.payments.payout;

import ci.butiki.messaging.ProcessedEvents;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.order.paid} : Commerce a accepté le paiement, le prix peut être reversé. Seule une commande
 * avec un paiement en ligne réussi ici donne un reversement. Un montant différent de celui encaissé part en file morte.
 */
class OrderPaidConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(OrderPaidConsumer.class);

    private final JsonMapper json;
    private final ProcessedEvents processed;
    private final TransactionTemplate transactions;
    private final PayoutStore store;
    private final Payouts payouts;

    OrderPaidConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            PayoutStore store,
            Payouts payouts) {
        this.json = json;
        this.processed = processed;
        this.transactions = transactions;
        this.store = store;
        this.payouts = payouts;
    }

    @RabbitListener(queues = OrderPaidMessaging.QUEUE)
    void onMessage(Message message) {
        UUID eventId;
        UUID shopId;
        UUID orderId;
        long amount;
        String currency;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!OrderPaidMessaging.KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            eventId = UUID.fromString(event.path("id").asString(""));
            shopId = UUID.fromString(event.path("shopId").asString(""));
            JsonNode data = event.path("data");
            orderId = UUID.fromString(data.path("orderId").asString(""));
            amount = data.path("totalAmount").asLong(-1);
            currency = data.path("currency").asString("");
        } catch (JacksonException | IllegalArgumentException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        var payment = store.paidPayment(shopId, orderId);
        if (payment.isEmpty()) {
            // Commande payée autrement qu'en ligne : rien à reverser.
            LOG.info("Commande {} sans paiement en ligne : pas de reversement", orderId);
            return;
        }
        if (payment.get().amount() != amount || !payment.get().currency().equals(currency)) {
            throw new AmqpRejectAndDontRequeueException("Montant différent du paiement pour la commande " + orderId);
        }
        Optional<UUID> added = transactions.execute(tx -> processed.markProcessed(OrderPaidMessaging.QUEUE, eventId)
                ? store.insert(shopId, payment.get().id())
                : Optional.empty());
        added.ifPresent(id -> payouts.process(shopId, id));
    }
}
