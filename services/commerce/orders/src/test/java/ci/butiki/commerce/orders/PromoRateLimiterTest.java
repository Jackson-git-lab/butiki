package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

class PromoRateLimiterTest {

    private static final String KEY = "commerce:promo-try:chez-awa:1.2.3.4";

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final SetOperations<String, String> set = mock();
    private final PromoRateLimiter limiter = new PromoRateLimiter(redis);

    PromoRateLimiterTest() {
        when(redis.opsForSet()).thenReturn(set);
    }

    @Test
    void upToTenDifferentCodesPass() {
        when(set.add(KEY, "ESSAI-10")).thenReturn(1L);
        when(set.size(KEY)).thenReturn(10L);
        when(redis.getExpire(KEY)).thenReturn(30L);

        assertThat(limiter.acquire("chez-awa", "1.2.3.4", "ESSAI-10")).isEmpty();
        verify(set, never()).remove(KEY, "ESSAI-10");
    }

    @Test
    void theEleventhDifferentCodeWaitsForTheEndOfTheMinuteAndIsNotKept() {
        when(set.add(KEY, "ESSAI-11")).thenReturn(1L);
        when(set.size(KEY)).thenReturn(11L);
        when(redis.getExpire(KEY)).thenReturn(42L);

        assertThat(limiter.acquire("chez-awa", "1.2.3.4", "ESSAI-11")).contains(Duration.ofSeconds(42));
        verify(set).remove(KEY, "ESSAI-11");
    }

    @Test
    void theFirstCodeStartsTheWindow() {
        when(set.add(KEY, "ESSAI-1")).thenReturn(1L);
        when(set.size(KEY)).thenReturn(1L);
        when(redis.getExpire(KEY)).thenReturn(-1L);

        assertThat(limiter.acquire("chez-awa", "1.2.3.4", "ESSAI-1")).isEmpty();
        verify(redis).expire(KEY, PromoRateLimiter.WINDOW);
    }

    @Test
    void aBrokenValkeyLetsTheCodesPass() {
        when(redis.opsForSet()).thenThrow(new IllegalStateException("Valkey injoignable"));

        assertThat(limiter.acquire("chez-awa", "1.2.3.4", "ESSAI-1")).isEmpty();
    }
}
