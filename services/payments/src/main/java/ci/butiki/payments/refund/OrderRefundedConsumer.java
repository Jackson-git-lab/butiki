package ci.butiki.payments.refund;

import ci.butiki.messaging.ProcessedEvents;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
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
 * Consomme {@code commerce.order.refunded} : le commerçant rembourse une commande. Selon le mode demandé, le payeur est
 * remboursé depuis le magasin de la boutique (le reversement est alors annulé s'il n'est pas parti), ou le
 * remboursement déjà fait par le commerçant est enregistré. Un paiement ou un montant inattendu part en file morte.
 */
class OrderRefundedConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(OrderRefundedConsumer.class);

    private final JsonMapper json;
    private final ProcessedEvents processed;
    private final TransactionTemplate transactions;
    private final RefundStore store;
    private final Refunds refunds;

    OrderRefundedConsumer(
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

    @RabbitListener(queues = OrderRefundedMessaging.REFUNDED_QUEUE)
    void onMessage(Message message) {
        UUID eventId;
        UUID shopId;
        UUID orderId;
        UUID paymentId;
        RefundMode mode;
        long totalAmount;
        String currency;
        long amount;
        LocalDate declaredOn = null;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!OrderRefundedMessaging.REFUNDED_KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            eventId = UUID.fromString(event.path("id").asString(""));
            shopId = UUID.fromString(event.path("shopId").asString(""));
            JsonNode data = event.path("data");
            orderId = UUID.fromString(data.path("orderId").asString(""));
            mode = RefundMode.valueOf(data.path("mode").asString(""));
            totalAmount = data.path("totalAmount").asLong(-1);
            currency = data.path("currency").asString("");
            JsonNode payment = data.path("paymentId");
            paymentId = payment.isMissingNode() || payment.isNull() ? null : UUID.fromString(payment.asString(""));
            amount = data.path("amount").asLong(-1);
            if (mode == RefundMode.DECLARED_BY_MERCHANT) {
                declaredOn = LocalDate.parse(data.path("declaredOn").asString(""));
            }
        } catch (JacksonException | IllegalArgumentException | DateTimeParseException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        if (paymentId == null) {
            // Commande sans paiement en ligne : rien n'a été encaissé par Butiki, rien à rembourser ici.
            LOG.info("Commande {} sans paiement en ligne : pas de remboursement à suivre", orderId);
            return;
        }
        try {
            if (mode == RefundMode.TRANSFER_FROM_STORE) {
                Optional<UUID> opened = transactions.execute(
                        tx -> processed.markProcessed(OrderRefundedMessaging.REFUNDED_QUEUE, eventId)
                                ? store.openTransfer(
                                        shopId, paymentId, orderId, RefundCause.ORDER_REFUNDED, totalAmount, currency)
                                : Optional.empty());
                opened.ifPresent(id -> refunds.process(shopId, id));
            } else {
                LocalDate day = declaredOn;
                transactions.executeWithoutResult(tx -> {
                    if (processed.markProcessed(OrderRefundedMessaging.REFUNDED_QUEUE, eventId)
                            && !store.declare(shopId, paymentId, orderId, amount, currency, day)) {
                        LOG.warn("Commande {} : paiement {} déjà remboursé, déclaration ignorée", orderId, paymentId);
                    }
                });
            }
        } catch (IllegalArgumentException e) {
            throw new AmqpRejectAndDontRequeueException(e.getMessage(), e);
        }
    }
}
