package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class CartCreationLimiterTest {

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final CartCreationLimiter limiter = new CartCreationLimiter(redis, 2);

    @Test
    void refusesTheCartsOverTheHourlyLimitOfAnAddress() {
        String key = "commerce:cart-new:203.0.113.9";
        when(redis.opsForValue()).thenReturn(values);
        when(values.increment(key)).thenReturn(1L, 2L, 3L);
        when(redis.getExpire(key)).thenReturn(120L);

        assertThat(limiter.acquire("203.0.113.9")).isEmpty();
        verify(redis).expire(key, CartCreationLimiter.WINDOW);
        assertThat(limiter.acquire("203.0.113.9")).isEmpty();
        assertThat(limiter.acquire("203.0.113.9")).contains(Duration.ofSeconds(120));
    }

    @Test
    void letsCartsThroughWhenValkeyIsDown() {
        when(redis.opsForValue()).thenThrow(new IllegalStateException("en panne"));

        assertThat(limiter.acquire("203.0.113.9")).isEmpty();
    }
}
