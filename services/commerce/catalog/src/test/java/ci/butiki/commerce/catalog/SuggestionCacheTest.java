package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.SearchResponse.Suggestion;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class SuggestionCacheTest {

    private final UUID shop = UUID.randomUUID();
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> values = mock();
    private final SuggestionCache cache =
            new SuggestionCache(redis, new SearchProperties(List.of("PRO"), 60, 120, Duration.ofSeconds(45)));

    SuggestionCacheTest() {
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void keysStartWithTheShopAndItsVersionAndAreKeptBriefly() {
        var suggestions = List.of(new Suggestion(UUID.randomUUID(), "Robe"));

        cache.put(shop, "ro", suggestions);

        verify(values)
                .set(
                        org.mockito.ArgumentMatchers.eq("commerce:suggest:" + shop + ":0:ro"),
                        org.mockito.ArgumentMatchers.contains("Robe"),
                        org.mockito.ArgumentMatchers.eq(Duration.ofSeconds(45)));
    }

    @Test
    void readsWhatWasStored() {
        UUID id = UUID.randomUUID();
        when(values.get("commerce:suggest-version:" + shop)).thenReturn("3");
        when(values.get("commerce:suggest:" + shop + ":3:ro"))
                .thenReturn("[{\"productId\":\"" + id + "\",\"name\":\"Robe\"}]");

        assertThat(cache.get(shop, "ro")).contains(List.of(new Suggestion(id, "Robe")));
    }

    @Test
    void aMissIsEmpty() {
        assertThat(cache.get(shop, "ro")).isEmpty();
    }

    @Test
    void aChangedProductBumpsTheVersionOfItsShopOnly() {
        cache.on(new ProductChanged(shop, UUID.randomUUID()));

        verify(values).increment("commerce:suggest-version:" + shop);
    }

    @Test
    void whenValkeyIsDownTheCacheIsJustEmptyAndNeverThrows() {
        when(values.get(anyString())).thenThrow(new IllegalStateException("hors ligne"));
        when(values.increment(anyString())).thenThrow(new IllegalStateException("hors ligne"));

        assertThat(cache.get(shop, "ro")).isEmpty();
        cache.invalidate(shop);
        cache.put(shop, "ro", List.of());
    }

    @Test
    void anUnreadableValueIsAMiss() {
        when(values.get("commerce:suggest:" + shop + ":0:ro")).thenReturn("pas du json");

        assertThat(cache.get(shop, "ro")).isEmpty();
    }
}
