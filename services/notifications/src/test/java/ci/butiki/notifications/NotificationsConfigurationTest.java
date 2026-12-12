package ci.butiki.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class NotificationsConfigurationTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));

    @Test
    void cachedValueIsReadOnceUntilItExpires() {
        var reads = new AtomicInteger();
        var depth = NotificationsConfiguration.cached(
                Duration.ofSeconds(30), clock, () -> (double) reads.incrementAndGet());

        assertThat(depth.get()).isEqualTo(1);
        clock.advance(Duration.ofSeconds(29));
        assertThat(depth.get()).isEqualTo(1);
        clock.advance(Duration.ofSeconds(2));
        assertThat(depth.get()).isEqualTo(2);
    }

    @Test
    void unreadableSourceKeepsTheLastValue() {
        var fail = new java.util.concurrent.atomic.AtomicBoolean();
        var depth = NotificationsConfiguration.cached(Duration.ofSeconds(30), clock, () -> {
            if (fail.get()) {
                throw new IllegalStateException("RabbitMQ injoignable");
            }
            return 3.0;
        });
        assertThat(depth.get()).isEqualTo(3);

        fail.set(true);
        clock.advance(Duration.ofMinutes(1));

        assertThat(depth.get()).isEqualTo(3);
    }
}
