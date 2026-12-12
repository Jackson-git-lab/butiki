package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class TrackingRateLimiterTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> values = mock();
    private final TrackingRateLimiter limiter = new TrackingRateLimiter(redis);

    TrackingRateLimiterTest() {
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void anAddressWithFewMissesIsNotBlocked() {
        when(values.get("commerce:tracking-miss:1.2.3.4")).thenReturn("19");

        assertThat(limiter.blocked("1.2.3.4")).isEmpty();
    }

    @Test
    void anAddressWithoutAnyMissIsNotBlocked() {
        assertThat(limiter.blocked("1.2.3.4")).isEmpty();
    }

    @Test
    void anAddressOverTheLimitWaitsForTheEndOfTheWindow() {
        when(values.get("commerce:tracking-miss:1.2.3.4")).thenReturn("20");
        when(redis.getExpire("commerce:tracking-miss:1.2.3.4")).thenReturn(42L);

        assertThat(limiter.blocked("1.2.3.4")).contains(Duration.ofSeconds(42));
    }

    @Test
    void aCounterWithoutExpiryIsGivenOneSoItDoesNotBlockForever() {
        when(values.get("commerce:tracking-miss:1.2.3.4")).thenReturn("50");
        when(redis.getExpire("commerce:tracking-miss:1.2.3.4")).thenReturn(-1L);

        assertThat(limiter.blocked("1.2.3.4")).contains(TrackingRateLimiter.WINDOW);
        verify(redis).expire("commerce:tracking-miss:1.2.3.4", TrackingRateLimiter.WINDOW);
    }

    @Test
    void theFirstMissStartsTheWindowAndTheNextOnesDoNot() {
        when(values.increment("commerce:tracking-miss:1.2.3.4")).thenReturn(1L, 2L);

        limiter.miss("1.2.3.4");
        limiter.miss("1.2.3.4");

        verify(redis).expire("commerce:tracking-miss:1.2.3.4", TrackingRateLimiter.WINDOW);
        verify(redis, org.mockito.Mockito.times(1))
                .expire("commerce:tracking-miss:1.2.3.4", TrackingRateLimiter.WINDOW);
    }

    @Test
    void whenValkeyIsDownNeitherCheckingNorCountingFails() {
        when(values.get("commerce:tracking-miss:1.2.3.4")).thenThrow(new IllegalStateException("down"));
        when(values.increment("commerce:tracking-miss:1.2.3.4")).thenThrow(new IllegalStateException("down"));

        assertThat(limiter.blocked("1.2.3.4")).isEmpty();
        limiter.miss("1.2.3.4");
        verify(redis, never())
                .expire(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(Duration.class));
    }
}
