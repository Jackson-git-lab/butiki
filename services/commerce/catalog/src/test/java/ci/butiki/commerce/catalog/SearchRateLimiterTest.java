package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.SearchRateLimiter.Kind;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class SearchRateLimiterTest {

    private final UUID shop = UUID.randomUUID();
    private final String search = "commerce:search-rate:search:" + shop + ":1.2.3.4";
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> values = mock();
    private final SearchRateLimiter limiter =
            new SearchRateLimiter(redis, new SearchProperties(java.util.List.of("PRO"), 3, 5, Duration.ofSeconds(60)));

    SearchRateLimiterTest() {
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void theFirstRequestStartsTheWindow() {
        when(values.increment(search)).thenReturn(1L);

        assertThat(limiter.hit(Kind.SEARCH, shop, "1.2.3.4")).isEmpty();
        verify(redis).expire(search, SearchRateLimiter.WINDOW);
    }

    @Test
    void requestsUpToTheLimitPass() {
        when(values.increment(search)).thenReturn(3L);

        assertThat(limiter.hit(Kind.SEARCH, shop, "1.2.3.4")).isEmpty();
        verify(redis, never()).expire(search, SearchRateLimiter.WINDOW);
    }

    @Test
    void theNextOneWaitsForTheEndOfTheWindow() {
        when(values.increment(search)).thenReturn(4L);
        when(redis.getExpire(search)).thenReturn(42L);

        assertThat(limiter.hit(Kind.SEARCH, shop, "1.2.3.4")).contains(Duration.ofSeconds(42));
    }

    @Test
    void aCounterWithoutExpiryIsGivenOneSoItDoesNotBlockForever() {
        when(values.increment(search)).thenReturn(10L);
        when(redis.getExpire(search)).thenReturn(-1L);

        assertThat(limiter.hit(Kind.SEARCH, shop, "1.2.3.4")).contains(SearchRateLimiter.WINDOW);
        verify(redis).expire(search, SearchRateLimiter.WINDOW);
    }

    @Test
    void suggestionsHaveTheirOwnCounterAndLimit() {
        String suggest = "commerce:search-rate:suggest:" + shop + ":1.2.3.4";
        when(values.increment(suggest)).thenReturn(5L);

        assertThat(limiter.hit(Kind.SUGGEST, shop, "1.2.3.4")).isEmpty();
    }

    @Test
    void theKeyHoldsTheShopAndTheAddress() {
        when(values.increment(search)).thenReturn(1L);

        limiter.hit(Kind.SEARCH, shop, "1.2.3.4");

        verify(values).increment(search);
    }

    @Test
    void whenValkeyIsDownRequestsPass() {
        when(values.increment(search)).thenThrow(new IllegalStateException("hors ligne"));

        assertThat(limiter.hit(Kind.SEARCH, shop, "1.2.3.4")).isEmpty();
    }
}
