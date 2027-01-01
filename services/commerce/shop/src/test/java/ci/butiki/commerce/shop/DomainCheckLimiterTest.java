package ci.butiki.commerce.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class DomainCheckLimiterTest {

    private final UUID shopId = UUID.randomUUID();
    private final String key = "commerce:domain-check:" + shopId;
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);

    private final DomainCheckLimiter limiter = new DomainCheckLimiter(redis);

    @Test
    void theFirstCheckOpensTheWindow() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.increment(key)).thenReturn(1L);
        when(redis.getExpire(key)).thenReturn(-1L);

        assertThat(limiter.acquire(shopId)).isEmpty();

        verify(redis).expire(key, Duration.ofHours(1));
    }

    @Test
    void beyondTenChecksTheShopWaits() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.increment(key)).thenReturn(11L);
        when(redis.getExpire(key)).thenReturn(120L);

        assertThat(limiter.acquire(shopId)).contains(Duration.ofSeconds(120));
    }

    @Test
    void checksGoThroughWhenValkeyIsDown() {
        when(redis.opsForValue()).thenThrow(new IllegalStateException("injoignable"));

        assertThat(limiter.acquire(shopId)).isEmpty();
    }
}
