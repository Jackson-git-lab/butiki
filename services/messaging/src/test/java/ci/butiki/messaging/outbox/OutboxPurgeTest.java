package ci.butiki.messaging.outbox;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class OutboxPurgeTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");
    private static final Instant CUTOFF = Instant.parse("2026-12-13T10:00:00Z");

    private final OutboxStore store = mock(OutboxStore.class);
    private final OutboxProperties properties = new OutboxProperties(
            List.of("orders.outbox_events", "catalog.outbox_events"),
            "butiki.commerce",
            100,
            Duration.ofSeconds(1),
            Duration.ofMinutes(1),
            Duration.ofSeconds(5),
            Duration.ofDays(7),
            Duration.ofHours(1),
            2);
    private final OutboxPurge purge = new OutboxPurge(store, properties, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void purgesEachTableByBatchesUntilABatchIsNotFull() {
        when(store.purgePublished("orders.outbox_events", CUTOFF, 2)).thenReturn(2, 1);
        when(store.purgePublished("catalog.outbox_events", CUTOFF, 2)).thenReturn(0);

        purge.run();

        verify(store, times(2)).purgePublished("orders.outbox_events", CUTOFF, 2);
        verify(store, times(1)).purgePublished("catalog.outbox_events", CUTOFF, 2);
    }

    @Test
    void aFailingTableDoesNotStopTheOthers() {
        when(store.purgePublished(eq("orders.outbox_events"), any(), anyInt())).thenThrow(new IllegalStateException());
        when(store.purgePublished(eq("catalog.outbox_events"), any(), anyInt())).thenReturn(0);

        purge.run();

        verify(store).purgePublished("catalog.outbox_events", CUTOFF, 2);
        verify(store, never()).markPublished(any(), any());
    }
}
