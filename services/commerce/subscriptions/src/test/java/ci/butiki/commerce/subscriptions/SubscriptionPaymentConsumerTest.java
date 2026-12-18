package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.subscriptions.SubscriptionPayments.Settlement;
import ci.butiki.messaging.ProcessedEvents;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

class SubscriptionPaymentConsumerTest {

    private static final String QUEUE = "commerce.subscription-payments";

    private final ProcessedEvents processed = mock(ProcessedEvents.class);
    private final SubscriptionPayments payments = mock(SubscriptionPayments.class);
    private final SubscriptionPaymentConsumer consumer = new SubscriptionPaymentConsumer(
            JsonMapper.builder().build(),
            processed,
            new TransactionTemplate(mock(org.springframework.transaction.PlatformTransactionManager.class)),
            payments);
    private final UUID event = UUID.randomUUID();
    private final UUID shop = UUID.randomUUID();
    private final UUID charge = UUID.randomUUID();
    private final UUID payment = UUID.randomUUID();

    private Message message(String type, int version, String purpose) {
        String json = """
                {"id":"%s","type":"%s","version":%d,"occurredAt":"2026-12-17T08:30:00Z","shopId":"%s",
                 "data":{"paymentId":"%s","orderId":"%s","amount":5000,"currency":"XOF","grossAmount":5153,
                         "purpose":"%s","late":false}}
                """.formatted(event, type, version, shop, payment, charge, purpose);
        return new Message(json.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }

    @Test
    void aConfirmedSubscriptionPaymentIsAppliedWithTheEnvelopeTime() {
        when(processed.markProcessed(QUEUE, event)).thenReturn(true);

        consumer.onMessage(message("payments.payment.confirmed", 1, "SUBSCRIPTION"));

        var settlement = ArgumentCaptor.forClass(Settlement.class);
        verify(payments).settle(settlement.capture());
        assertThat(settlement.getValue())
                .isEqualTo(new Settlement(shop, charge, payment, 5000, "XOF", Instant.parse("2026-12-17T08:30:00Z")));
    }

    @Test
    void aDeliveredTwiceEventIsAppliedOnce() {
        when(processed.markProcessed(QUEUE, event)).thenReturn(false);

        consumer.onMessage(message("payments.payment.confirmed", 1, "SUBSCRIPTION"));

        verify(payments, never()).settle(any());
    }

    @Test
    void ordersAndFailuresAreAcknowledgedWithoutEffect() {
        consumer.onMessage(message("payments.payment.confirmed", 1, "ORDER"));
        consumer.onMessage(message("payments.payment.failed", 1, "SUBSCRIPTION"));

        verify(processed, never()).markProcessed(any(), any());
        verify(payments, never()).settle(any());
    }

    @Test
    void anUnreadableOrUnknownVersionMessageGoesToTheDeadLetterQueue() {
        assertThatThrownBy(() -> consumer.onMessage(message("payments.payment.confirmed", 2, "SUBSCRIPTION")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        Message garbage = new Message("pas du json".getBytes(StandardCharsets.UTF_8), new MessageProperties());
        assertThatThrownBy(() -> consumer.onMessage(garbage)).isInstanceOf(AmqpRejectAndDontRequeueException.class);
        Message noCharge =
                new Message("""
                {"id":"%s","type":"payments.payment.confirmed","version":1,"occurredAt":"2026-12-17T08:30:00Z",
                 "shopId":"%s","data":{"purpose":"SUBSCRIPTION","amount":5000}}
                """.formatted(event, shop).getBytes(StandardCharsets.UTF_8), new MessageProperties());
        assertThatThrownBy(() -> consumer.onMessage(noCharge)).isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    void aPaymentThatMatchesNoChargeGoesToTheDeadLetterQueue() {
        when(processed.markProcessed(QUEUE, event)).thenReturn(true);
        org.mockito.Mockito.doThrow(new NoSuchElementException("Échéance inconnue"))
                .when(payments)
                .settle(any());

        assertThatThrownBy(() -> consumer.onMessage(message("payments.payment.confirmed", 1, "SUBSCRIPTION")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }
}
