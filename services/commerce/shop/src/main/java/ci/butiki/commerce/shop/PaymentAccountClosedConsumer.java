package ci.butiki.commerce.shop;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Consomme {@code payments.account.closed}. Rejouable : seule la première confirmation est gardée. */
class PaymentAccountClosedConsumer {

    private final JsonMapper json;
    private final ShopClosures closures;

    PaymentAccountClosedConsumer(JsonMapper json, ShopClosures closures) {
        this.json = json;
        this.closures = closures;
    }

    @RabbitListener(queues = PaymentAccountClosedMessaging.QUEUE)
    void onMessage(Message message) {
        UUID shopId;
        Instant closedAt;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!PaymentAccountClosedMessaging.KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            shopId = UUID.fromString(event.path("shopId").asString(""));
            closedAt = Instant.parse(event.path("data").path("closedAt").asString(""));
        } catch (JacksonException | IllegalArgumentException | DateTimeParseException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        closures.paymentsSettled(shopId, closedAt);
    }
}
