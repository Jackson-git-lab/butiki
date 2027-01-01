package ci.butiki.identity.team;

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
 * Consomme {@code commerce.shop.closed} : les invitations envoyées avant la fermeture sont annulées. Rejouable sans
 * registre des événements traités, l'annulation ne portant que sur les invitations antérieures à la date.
 */
class ShopClosedConsumer {

    private final JsonMapper json;
    private final Invitations invitations;

    ShopClosedConsumer(JsonMapper json, Invitations invitations) {
        this.json = json;
        this.invitations = invitations;
    }

    @RabbitListener(queues = ShopClosureMessaging.QUEUE)
    void onMessage(Message message) {
        UUID shopId;
        Instant closedAt;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!ShopClosureMessaging.KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            shopId = UUID.fromString(event.path("shopId").asString(""));
            closedAt = Instant.parse(event.path("data").path("closedAt").asString(""));
        } catch (JacksonException | IllegalArgumentException | DateTimeParseException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        invitations.cancelSentBefore(shopId, closedAt);
    }
}
