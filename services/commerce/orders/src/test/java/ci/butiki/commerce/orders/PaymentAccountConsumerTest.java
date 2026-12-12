package ci.butiki.commerce.orders;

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
import org.springframework.amqp.core.MessageProperties;
import tools.jackson.databind.json.JsonMapper;

class PaymentAccountConsumerTest {

    private static final UUID SHOP = UUID.randomUUID();
    private static final String EVENT = """
            {"id":"%s","type":"payments.account.changed","version":1,"occurredAt":"2026-12-12T10:00:00.000000Z",
             "shopId":"%s","correlationId":"c","data":{"status":"READY"}}""".formatted(UUID.randomUUID(), SHOP);

    private final OnlinePaymentStatuses statuses = mock(OnlinePaymentStatuses.class);
    private final PaymentAccountMessaging messaging = new PaymentAccountMessaging();
    private final PaymentAccountConsumer consumer =
            messaging.paymentAccountConsumer(JsonMapper.builder().build(), statuses);

    @Test
    void appliesTheStatusOfTheShop() {
        consumer.onMessage(message(EVENT));

        verify(statuses).apply(SHOP, OnlinePaymentStatus.READY, Instant.parse("2026-12-12T10:00:00Z"));
    }

    @Test
    void unusableMessagesGoToTheDeadLetterQueueWithoutRetry() {
        for (String body : new String[] {
            "pas du JSON",
            EVENT.replace("payments.account.changed", "autre.chose.faite"),
            EVENT.replace("\"version\":1", "\"version\":2"),
            EVENT.replace("READY", "INCONNU"),
            EVENT.replace(SHOP.toString(), "boutique")
        }) {
            assertThatThrownBy(() -> consumer.onMessage(message(body)))
                    .isInstanceOf(AmqpRejectAndDontRequeueException.class)
                    .satisfies(e ->
                            assertThat(PaymentAccountMessaging.isRejection(e)).isTrue());
        }
        verifyNoInteractions(statuses);
        assertThat(PaymentAccountMessaging.isRejection(new IllegalStateException()))
                .isFalse();
        assertThat(messaging.paymentAccountQueues().getDeclarables()).hasSize(6);
    }

    private static Message message(String body) {
        return new Message(body.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }
}
