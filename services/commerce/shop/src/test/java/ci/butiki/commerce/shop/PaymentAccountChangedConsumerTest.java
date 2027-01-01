package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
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

class PaymentAccountChangedConsumerTest {

    private final UUID shopId = UUID.randomUUID();
    private final IdentityVerifications verifications = mock(IdentityVerifications.class);
    private final PaymentAccountChangedConsumer consumer =
            new PaymentAccountChangedConsumer(JsonMapper.builder().build(), verifications);

    private Message message(String type, int version, String status) {
        String body = """
                {"type":"%s","version":%d,"shopId":"%s","occurredAt":"2027-01-01T10:00:00Z",
                 "data":{"status":"%s"}}""".formatted(type, version, shopId, status);
        return new Message(body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theStatusIsApplied() {
        consumer.onMessage(message("payments.account.changed", 1, "READY"));

        verify(verifications).apply(shopId, IdentityStatus.READY, Instant.parse("2027-01-01T10:00:00Z"));
    }

    @Test
    void anUnusableMessageGoesToTheDeadLetterQueue() {
        for (Message message : new Message[] {
            message("payments.account.closed", 1, "READY"),
            message("payments.account.changed", 2, "READY"),
            message("payments.account.changed", 1, "INCONNU"),
            new Message("pas du JSON".getBytes(StandardCharsets.UTF_8))
        }) {
            assertThatThrownBy(() -> consumer.onMessage(message)).isInstanceOf(AmqpRejectAndDontRequeueException.class);
        }

        verifyNoInteractions(verifications);
    }

    @Test
    void theQueueHasADeadLetterQueue() {
        assertThat(new PaymentAccountChangedMessaging().accountIdentityQueues().getDeclarables())
                .hasSize(6);
    }
}
