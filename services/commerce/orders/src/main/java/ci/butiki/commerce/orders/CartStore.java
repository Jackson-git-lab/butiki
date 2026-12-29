package ci.butiki.commerce.orders;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Paniers dans Valkey, un par boutique et par navigateur, effacés après un jour sans usage : chaque lecture ou
 * changement repousse l'échéance. Une échéance plus lointaine déjà posée n'est jamais raccourcie. Rien en base :
 * le navigateur garde le panier et le renvoie à la visite suivante.
 */
@Component
class CartStore {

    static final Duration TTL = Duration.ofDays(1);
    private static final TypeReference<List<CartLine>> LINES = new TypeReference<>() {};

    private final StringRedisTemplate redis;
    private final JsonMapper json = JsonMapper.builder().build();

    CartStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    boolean exists(UUID shopId, UUID cartId) {
        return Boolean.TRUE.equals(redis.hasKey(key(shopId, cartId)));
    }

    List<CartLine> load(UUID shopId, UUID cartId) {
        String key = key(shopId, cartId);
        String value = redis.opsForValue().get(key);
        if (value == null) {
            return List.of();
        }
        if (remaining(key).compareTo(TTL) < 0) {
            redis.expire(key, TTL);
        }
        return json.readValue(value, LINES);
    }

    void save(UUID shopId, UUID cartId, List<CartLine> lines) {
        String key = key(shopId, cartId);
        if (lines.isEmpty()) {
            redis.delete(key);
            return;
        }
        Duration remaining = remaining(key);
        redis.opsForValue().set(key, json.writeValueAsString(lines), remaining.compareTo(TTL) > 0 ? remaining : TTL);
    }

    private Duration remaining(String key) {
        Long seconds = redis.getExpire(key);
        return seconds == null || seconds < 0 ? Duration.ZERO : Duration.ofSeconds(seconds);
    }

    static String key(UUID shopId, UUID cartId) {
        return "commerce:cart:" + shopId + ":" + cartId;
    }
}
