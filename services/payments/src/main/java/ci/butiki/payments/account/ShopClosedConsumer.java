package ci.butiki.payments.account;

import ci.butiki.messaging.ProcessedEvents;
import java.util.UUID;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.shop.closed} : enregistre seulement la demande, {@link AccountClosureJob} fait le reste. Aucun
 * appel à Jèko ici : une panne ne renvoie pas le message en file morte.
 */
class ShopClosedConsumer {

    private final JsonMapper json;
    private final ProcessedEvents processed;
    private final TransactionTemplate transactions;
    private final AccountClosureStore closures;

    ShopClosedConsumer(
            JsonMapper json,
            ProcessedEvents processed,
            TransactionTemplate transactions,
            AccountClosureStore closures) {
        this.json = json;
        this.processed = processed;
        this.transactions = transactions;
        this.closures = closures;
    }

    @RabbitListener(queues = ShopClosedMessaging.QUEUE)
    void onMessage(Message message) {
        UUID eventId;
        UUID shopId;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!ShopClosedMessaging.KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            eventId = UUID.fromString(event.path("id").asString(""));
            shopId = UUID.fromString(event.path("shopId").asString(""));
        } catch (JacksonException | IllegalArgumentException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        transactions.executeWithoutResult(tx -> {
            if (processed.markProcessed(ShopClosedMessaging.QUEUE, eventId)) {
                closures.request(shopId);
            }
        });
    }
}
