package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.StockUnavailableException;
import ci.butiki.messaging.ProcessedEvents;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

class PaymentResultConsumerTest {

    private static final UUID EVENT_ID = UUID.randomUUID();
    private static final UUID PAYMENT = UUID.randomUUID();
    private static final UUID ORDER = UUID.randomUUID();
    private static final String EVENT = """
            {"id":"%s","type":"payments.payment.confirmed","version":1,"occurredAt":"2026-12-12T10:00:00Z",
             "shopId":"%s","correlationId":"c","data":{"paymentId":"%s","orderId":"%s","provider":"WAVE",
             "amount":11500,"currency":"XOF","providerReference":"tx","purpose":"ORDER","late":true}}""".formatted(EVENT_ID, UUID.randomUUID(), PAYMENT, ORDER);
    private static final ConfirmedPayment EXPECTED = new ConfirmedPayment(PAYMENT, ORDER, 11_500, "XOF", true);

    private final ProcessedEvents processed = mock(ProcessedEvents.class);
    private final Orders orders = mock(Orders.class);
    private final PaymentResultConsumer consumer = new PaymentResultConsumer(
            JsonMapper.builder().build(), processed, TransactionOperations.withoutTransaction(), orders);

    @Test
    void aConfirmationIsAppliedOnce() {
        when(processed.markProcessed(PaymentResultMessaging.QUEUE, EVENT_ID)).thenReturn(true, false);

        consumer.onMessage(message(EVENT));
        consumer.onMessage(message(EVENT));

        verify(orders).confirmPayment(EXPECTED, true);
    }

    @Test
    void withoutStockTheConfirmationIsAppliedAgainWithoutRetaking() {
        when(processed.markProcessed(any(), any())).thenReturn(true);
        doThrow(new StockUnavailableException(List.of())).when(orders).confirmPayment(EXPECTED, true);

        consumer.onMessage(message(EVENT));

        verify(orders).confirmPayment(EXPECTED, false);
    }

    @Test
    void failuresAndSubscriptionsChangeNoOrder() {
        consumer.onMessage(message(EVENT.replace("payment.confirmed", "payment.failed")));
        consumer.onMessage(message(EVENT.replace("ORDER\"", "SUBSCRIPTION\"")));

        verifyNoInteractions(orders, processed);
    }

    @Test
    void aFailedSubscriptionPaymentIsNotAnOrder() {
        String failed = EVENT.replace("payment.confirmed", "payment.failed")
                .replace("ORDER\"", "SUBSCRIPTION\"")
                .replace(ORDER.toString(), "echeance-abonnement");

        consumer.onMessage(message(failed));

        verifyNoInteractions(orders, processed);
    }

    @Test
    void unusableMessagesGoToTheDeadLetterQueueWithoutRetry() {
        for (String body : new String[] {
            "pas du JSON",
            EVENT.replace("payments.payment.confirmed", "autre.chose.faite"),
            EVENT.replace("\"version\":1", "\"version\":2"),
            EVENT.replace("11500", "\"beaucoup\""),
            EVENT.replace(ORDER.toString(), "commande")
        }) {
            assertThatThrownBy(() -> consumer.onMessage(message(body)))
                    .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        }
        verify(orders, never()).confirmPayment(any(), anyBoolean());

        when(processed.markProcessed(any(), any())).thenReturn(true);
        doThrow(new NoSuchElementException("Commande inconnue")).when(orders).confirmPayment(EXPECTED, true);
        assertThatThrownBy(() -> consumer.onMessage(message(EVENT)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThat(new PaymentResultMessaging().paymentResultQueues().getDeclarables())
                .hasSize(7);
    }

    private static Message message(String body) {
        return new Message(body.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }
}
