package ci.butiki.payments.payment;

import java.util.UUID;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code commerce.order.cancelled} : la commande ne peut plus être payée. Un essai déjà ouvert reste relu
 * chez Jèko, l'argent peut encore arriver. Recevoir deux fois l'événement ne change rien.
 */
class OrderCancellationConsumer {

    private final JsonMapper json;
    private final CancelledOrders cancelled;

    OrderCancellationConsumer(JsonMapper json, CancelledOrders cancelled) {
        this.json = json;
        this.cancelled = cancelled;
    }

    @RabbitListener(queues = OrderCancellationMessaging.QUEUE)
    void onMessage(Message message) {
        UUID shopId;
        UUID orderId;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!OrderCancellationMessaging.KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            shopId = UUID.fromString(event.path("shopId").asString(""));
            orderId = UUID.fromString(event.path("data").path("orderId").asString(""));
        } catch (JacksonException | IllegalArgumentException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        cancelled.add(shopId, orderId);
    }
}
