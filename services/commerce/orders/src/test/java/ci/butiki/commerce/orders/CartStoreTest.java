package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class CartStoreTest {

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final CartStore store = new CartStore(redis);
    private final UUID shopId = UUID.randomUUID();
    private final UUID cartId = UUID.randomUUID();

    @Test
    void usingACartPushesBackItsExpiryWithoutEverShorteningIt() {
        when(redis.opsForValue()).thenReturn(values);
        var lines = List.of(new CartLine(UUID.randomUUID(), null, 1, null));
        String key = CartStore.key(shopId, cartId);
        when(values.get(key)).thenReturn("[]");

        when(redis.getExpire(key)).thenReturn(60L);
        store.load(shopId, cartId);
        verify(redis).expire(key, CartStore.TTL);

        long weeks = Duration.ofDays(20).toSeconds();
        when(redis.getExpire(key)).thenReturn(weeks);
        store.load(shopId, cartId);
        store.save(shopId, cartId, lines);
        verify(redis, times(1)).expire(key, CartStore.TTL);
        verify(values).set(eq(key), anyString(), eq(Duration.ofSeconds(weeks)));
    }

    @Test
    void keepsTheCartAsJsonForADayAndDeletesItOnceEmpty() {
        when(redis.opsForValue()).thenReturn(values);
        var line = new CartLine(UUID.randomUUID(), null, 2, 1_000L);
        String key = "commerce:cart:" + shopId + ":" + cartId;

        store.save(shopId, cartId, List.of(line));
        var json = ArgumentCaptor.forClass(String.class);
        verify(values).set(eq(key), json.capture(), eq(CartStore.TTL));

        when(values.get(key)).thenReturn(json.getValue());
        assertThat(store.load(shopId, cartId)).containsExactly(line);

        store.save(shopId, cartId, List.of());
        verify(redis).delete(key);

        when(values.get(anyString())).thenReturn(null);
        assertThat(store.load(shopId, UUID.randomUUID())).isEmpty();
    }
}
