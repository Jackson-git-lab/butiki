package ci.butiki.commerce.shop;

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

class PaymentAccountClosedConsumerTest {

    private final UUID shopId = UUID.randomUUID();
    private final ShopClosures closures = mock(ShopClosures.class);
    private final PaymentAccountClosedConsumer consumer =
            new PaymentAccountClosedConsumer(JsonMapper.builder().build(), closures);

    private Message message(String type, String data) {
        String body = """
                {"type":"%s","version":1,"shopId":"%s","data":%s}""".formatted(type, shopId, data);
        return new Message(body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theConfirmationIsRecorded() {
        consumer.onMessage(message("payments.account.closed", "{\"closedAt\":\"2026-12-29T10:00:00Z\"}"));

        verify(closures).paymentsSettled(shopId, Instant.parse("2026-12-29T10:00:00Z"));
    }

    @Test
    void anUnusableMessageGoesToTheDeadLetterQueue() {
        assertThatThrownBy(() -> consumer.onMessage(message("payments.account.closed", "{}")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> consumer.onMessage(message("payments.account.changed", "{}")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        verifyNoInteractions(closures);
    }
}
