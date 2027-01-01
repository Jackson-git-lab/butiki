package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Period;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class ReportLimiterTest {

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ReportLimiter limiter = new ReportLimiter(redis, new ReportProperties(5, Period.ofYears(1)));

    ReportLimiterTest() {
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void fiveReportsAnHourThenNoMore() {
        when(values.increment("commerce:report-rate:abc")).thenReturn(1L, 5L, 6L);

        assertThat(limiter.allows("abc")).isTrue();
        assertThat(limiter.allows("abc")).isTrue();
        assertThat(limiter.allows("abc")).isFalse();
        verify(redis).expire("commerce:report-rate:abc", ReportLimiter.WINDOW);
    }

    @Test
    void reportsPassWhenValkeyIsDown() {
        when(values.increment("commerce:report-rate:abc")).thenThrow(new RedisConnectionFailureException("arrêté"));

        assertThat(limiter.allows("abc")).isTrue();
    }
}
