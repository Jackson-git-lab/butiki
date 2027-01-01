package ci.butiki.identity.team;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import tools.jackson.databind.json.JsonMapper;

class ShopClosedConsumerTest {

    private final Invitations invitations = mock(Invitations.class);
    private final ShopClosedConsumer consumer =
            new ShopClosedConsumer(JsonMapper.builder().build(), invitations);

    @Test
    void cancelsTheInvitationsSentBeforeTheClosure() {
        UUID shopId = UUID.randomUUID();

        receive("""
                {"type":"commerce.shop.closed","version":1,"shopId":"%s","data":{"closedAt":"2027-01-01T10:00:00Z"}}
                """.formatted(shopId));

        verify(invitations).cancelSentBefore(shopId, Instant.parse("2027-01-01T10:00:00Z"));
    }

    @Test
    void rejectsAnUnexpectedOrUnreadableEvent() {
        for (String body : new String[] {
            "pas du JSON",
            "{\"type\":\"commerce.shop.reopened\",\"version\":1}",
            "{\"type\":\"commerce.shop.closed\",\"version\":1,\"shopId\":\"" + UUID.randomUUID() + "\",\"data\":{}}"
        }) {
            assertThatThrownBy(() -> receive(body)).isInstanceOf(AmqpRejectAndDontRequeueException.class);
        }
        verifyNoInteractions(invitations);
    }

    private void receive(String body) {
        consumer.onMessage(new Message(body.getBytes(StandardCharsets.UTF_8)));
    }
}
