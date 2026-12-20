package ci.butiki.messaging.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.ConnectException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.transaction.support.TransactionOperations;

class OutboxRelayTest {

    private static final String TABLE = "orders.outbox_events";

    private final OutboxStore store = mock(OutboxStore.class);
    private final EventPublisher publisher = mock(EventPublisher.class);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-10T10:00:00Z"));
    private final OutboxProperties properties = new OutboxProperties(
            List.of(TABLE),
            "butiki.commerce",
            2,
            Duration.ofSeconds(1),
            Duration.ofSeconds(5),
            Duration.ofSeconds(5),
            Duration.ofDays(7),
            Duration.ofHours(1),
            1000);

    private OutboxRelay relay;

    @BeforeEach
    void setUp() {
        relay = new OutboxRelay(store, publisher, TransactionOperations.withoutTransaction(), properties, clock);
    }

    @Test
    void publishesThenMarksEachBatchUntilTheTableIsEmpty() {
        List<PendingEvent> first = events(2);
        List<PendingEvent> last = events(1);
        when(store.lockBatch(TABLE, 2)).thenReturn(first, last);

        relay.run();

        verify(publisher).publish(first);
        verify(store).markPublished(TABLE, ids(first));
        verify(publisher).publish(last);
        verify(store).markPublished(TABLE, ids(last));
        verify(store, times(2)).lockBatch(TABLE, 2);
    }

    @Test
    void nothingIsMarkedWhenTheBrokerFailsAndTheBatchIsRetriedAfterABackoff() {
        List<PendingEvent> batch = events(1);
        when(store.lockBatch(TABLE, 2)).thenReturn(batch);
        doThrow(new AmqpConnectException(new ConnectException("refused")))
                .doNothing()
                .when(publisher)
                .publish(batch);

        relay.run();
        verify(store, never()).markPublished(any(), any());

        // Pendant l'attente (1 s après le premier échec), le relais ne réessaie pas.
        clock.advance(Duration.ofMillis(500));
        relay.run();
        verify(store, times(1)).lockBatch(TABLE, 2);

        clock.advance(Duration.ofSeconds(1));
        relay.run();
        verify(store).markPublished(TABLE, ids(batch));
    }

    @Test
    void backoffDoublesAndIsCapped() {
        when(store.lockBatch(eq(TABLE), anyInt())).thenThrow(new IllegalStateException("base indisponible"));
        relay.run();

        // Attentes après 1, 2, 3, 4 échecs : 1 s, 2 s, 4 s, puis 5 s (plafond).
        for (int wait : new int[] {1, 2, 4, 5}) {
            int calls = attempts();
            clock.advance(Duration.ofSeconds(wait).minusMillis(1));
            relay.run();
            assertThat(attempts()).isEqualTo(calls);
            clock.advance(Duration.ofMillis(1));
            relay.run();
            assertThat(attempts()).isEqualTo(calls + 1);
        }
    }

    private int attempts() {
        return mockingDetails(store).getInvocations().size();
    }

    private static List<PendingEvent> events(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> {
                    UUID id = UUID.randomUUID();
                    return new PendingEvent(id, "commerce.order.created", null, "{\"id\":\"" + id + "\"}");
                })
                .toList();
    }

    private static List<UUID> ids(List<PendingEvent> events) {
        return events.stream().map(PendingEvent::id).toList();
    }

    private static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
