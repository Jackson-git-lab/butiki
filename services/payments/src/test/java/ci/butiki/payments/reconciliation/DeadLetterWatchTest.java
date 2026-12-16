package ci.butiki.payments.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;

class DeadLetterWatchTest {

    private final AmqpAdmin admin = mock(AmqpAdmin.class);
    private final DeadLetterWatch watch = new DeadLetterWatch(admin);
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    private double depth(String queue) {
        return registry.get("butiki.payments.dlq").tag("queue", queue).gauge().value();
    }

    @Test
    void theOrderPaidDeadLetterQueueIsWatchedAndShowsItsDepth() {
        when(admin.getQueueInfo(anyString())).thenReturn(null);
        when(admin.getQueueInfo("payments.order-paid.dlq"))
                .thenReturn(new QueueInformation("payments.order-paid.dlq", 3, 1));
        watch.bindTo(registry);

        assertThat(depth("payments.order-paid.dlq")).isZero();
        watch.check();

        assertThat(depth("payments.order-paid.dlq")).isEqualTo(3);
        assertThat(depth("payments.order-refunded.dlq")).isZero();
        assertThat(DeadLetterWatch.QUEUES).contains("payments.order-paid.dlq", "payments.order-payment-declined.dlq");
    }

    @Test
    void aBrokerThatDoesNotAnswerKeepsTheLastValue() {
        when(admin.getQueueInfo("payments.order-paid.dlq"))
                .thenReturn(new QueueInformation("payments.order-paid.dlq", 2, 1));
        watch.bindTo(registry);
        watch.check();

        when(admin.getQueueInfo(anyString())).thenThrow(new IllegalStateException("coupé"));
        watch.check();

        assertThat(depth("payments.order-paid.dlq")).isEqualTo(2);
    }
}
