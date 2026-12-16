package ci.butiki.payments.refund;

import ci.butiki.messaging.ProcessedEvents;
import java.util.Optional;
import java.util.UUID;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.order.payment-declined} : Commerce n'a pas pu appliquer un paiement confirmé (paiement tardif
 * sans stock, commande annulée ou déjà payée). Le payeur est remboursé depuis le magasin de la boutique, du prix payé
 * seulement. Un prix ou une devise différents de ceux du paiement partent en file morte.
 */
class PaymentDeclinedConsumer {

    private final JsonMapper json;
    private final ProcessedEvents processed;
    private final TransactionTemplate transactions;
    private final RefundStore store;
    private final Refunds refunds;

    PaymentDeclinedConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            RefundStore store,
            Refunds refunds) {
        this.json = json;
        this.processed = processed;
        this.transactions = transactions;
        this.store = store;
        this.refunds = refunds;
    }

    @RabbitListener(queues = OrderRefundedMessaging.DECLINED_QUEUE)
    void onMessage(Message message) {
        UUID eventId;
        UUID shopId;
        UUID orderId;
        UUID paymentId;
        long amount;
        String currency;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!OrderRefundedMessaging.DECLINED_KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            eventId = UUID.fromString(event.path("id").asString(""));
            shopId = UUID.fromString(event.path("shopId").asString(""));
            JsonNode data = event.path("data");
            orderId = UUID.fromString(data.path("orderId").asString(""));
            paymentId = UUID.fromString(data.path("paymentId").asString(""));
            amount = data.path("amount").asLong(-1);
            currency = data.path("currency").asString("");
        } catch (JacksonException | IllegalArgumentException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        try {
            Optional<UUID> opened = transactions.execute(tx -> processed.markProcessed(
                            OrderRefundedMessaging.DECLINED_QUEUE, eventId)
                    ? store.openTransfer(shopId, paymentId, orderId, RefundCause.PAYMENT_DECLINED, amount, currency)
                    : Optional.empty());
            opened.ifPresent(id -> refunds.process(shopId, id));
        } catch (IllegalArgumentException e) {
            throw new AmqpRejectAndDontRequeueException(e.getMessage(), e);
        }
    }
}
