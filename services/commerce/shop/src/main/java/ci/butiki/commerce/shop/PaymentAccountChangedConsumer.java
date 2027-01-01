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

/** Consomme {@code payments.account.changed}. Idempotent : la date de l'événement départage les messages. */
class PaymentAccountChangedConsumer {

    private final JsonMapper json;
    private final IdentityVerifications verifications;

    PaymentAccountChangedConsumer(JsonMapper json, IdentityVerifications verifications) {
        this.json = json;
        this.verifications = verifications;
    }

    @RabbitListener(queues = PaymentAccountChangedMessaging.QUEUE)
    void onMessage(Message message) {
        UUID shopId;
        IdentityStatus status;
        Instant occurredAt;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!PaymentAccountChangedMessaging.KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            shopId = UUID.fromString(event.path("shopId").asString(""));
            status = IdentityStatus.valueOf(event.path("data").path("status").asString(""));
            occurredAt = Instant.parse(event.path("occurredAt").asString(""));
        } catch (JacksonException | IllegalArgumentException | DateTimeParseException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        verifications.apply(shopId, status, occurredAt);
    }
}
