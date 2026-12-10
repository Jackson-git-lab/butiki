package ci.butiki.commerce.orders;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Paniers dans Valkey, un par boutique et par navigateur, effacés après 30 jours sans changement. Rien en base :
 * un panier abandonné ne coûte rien, et il est retrouvé d'un appareil à l'autre tant que le navigateur garde son
 * identifiant.
 */
@Component
class CartStore {

    static final Duration TTL = Duration.ofDays(30);
    private static final TypeReference<List<CartLine>> LINES = new TypeReference<>() {};

    private final StringRedisTemplate redis;
    private final JsonMapper json = JsonMapper.builder().build();

    CartStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    List<CartLine> load(UUID shopId, UUID cartId) {
        String value = redis.opsForValue().get(key(shopId, cartId));
        return value == null ? List.of() : json.readValue(value, LINES);
    }

    void save(UUID shopId, UUID cartId, List<CartLine> lines) {
        if (lines.isEmpty()) {
            redis.delete(key(shopId, cartId));
        } else {
            redis.opsForValue().set(key(shopId, cartId), json.writeValueAsString(lines), TTL);
        }
    }

    static String key(UUID shopId, UUID cartId) {
        return "commerce:cart:" + shopId + ":" + cartId;
    }
}
