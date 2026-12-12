package ci.butiki.commerce.orders;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consomme {@code payments.account.changed}. Idempotent : la date de l'événement départage les messages. Un message
 * inutilisable part tout de suite en file morte.
 */
class PaymentAccountConsumer {

    private final JsonMapper json;
    private final OnlinePaymentStatuses statuses;

    PaymentAccountConsumer(JsonMapper json, OnlinePaymentStatuses statuses) {
        this.json = json;
        this.statuses = statuses;
    }

    @RabbitListener(queues = PaymentAccountMessaging.QUEUE)
    void onMessage(Message message) {
        UUID shopId;
        OnlinePaymentStatus status;
        Instant occurredAt;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!PaymentAccountMessaging.KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            shopId = UUID.fromString(event.path("shopId").asString(""));
            status = OnlinePaymentStatus.valueOf(
                    event.path("data").path("status").asString(""));
            occurredAt = Instant.parse(event.path("occurredAt").asString(""));
        } catch (JacksonException | IllegalArgumentException | DateTimeParseException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        statuses.apply(shopId, status, occurredAt);
    }
}
