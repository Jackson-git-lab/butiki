package ci.butiki.commerce.privacy;

import java.util.UUID;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Consomme {@code identity.account.erasure-requested}. Rejouable. */
class AccountErasureConsumer {

    private final JsonMapper json;
    private final AccountErasure erasure;

    AccountErasureConsumer(JsonMapper json, AccountErasure erasure) {
        this.json = json;
        this.erasure = erasure;
    }

    @RabbitListener(queues = AccountErasureMessaging.QUEUE)
    void onMessage(Message message) {
        UUID requestId;
        UUID accountId;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!AccountErasureMessaging.KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            requestId = UUID.fromString(event.path("data").path("requestId").asString(""));
            accountId = UUID.fromString(event.path("data").path("accountId").asString(""));
        } catch (JacksonException | IllegalArgumentException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        erasure.process(requestId, accountId);
    }
}
