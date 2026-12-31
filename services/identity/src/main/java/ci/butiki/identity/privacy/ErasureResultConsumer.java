package ci.butiki.identity.privacy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Consomme {@code commerce.account.erasure-processed}. Rejouable. */
class ErasureResultConsumer {

    private final JsonMapper json;
    private final AccountDeletions deletions;

    ErasureResultConsumer(JsonMapper json, AccountDeletions deletions) {
        this.json = json;
        this.deletions = deletions;
    }

    @RabbitListener(queues = ErasureMessaging.QUEUE)
    void onMessage(Message message) {
        UUID eventId;
        ErasureOutcome outcome;
        try {
            JsonNode event = json.readTree(message.getBody());
            if (!ErasureMessaging.KEY.equals(event.path("type").asString(""))
                    || event.path("version").asInt(0) != 1) {
                throw new AmqpRejectAndDontRequeueException("Type ou version d'événement inattendu");
            }
            eventId = UUID.fromString(event.path("id").asString(""));
            JsonNode data = event.path("data");
            List<String> reasons = new ArrayList<>();
            data.path("reasons").forEach(reason -> reasons.add(reason.asString("")));
            outcome = new ErasureOutcome(
                    UUID.fromString(data.path("requestId").asString("")),
                    UUID.fromString(data.path("accountId").asString("")),
                    ErasureOutcome.Result.valueOf(data.path("outcome").asString("")),
                    reasons,
                    data.path("bannedMerchant").asBoolean(false));
        } catch (JacksonException | IllegalArgumentException e) {
            throw new AmqpRejectAndDontRequeueException("Événement illisible", e);
        }
        deletions.apply(eventId, outcome);
    }
}
