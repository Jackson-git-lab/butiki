package ci.butiki.commerce.orders;

import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Statistiques gardées {@link StatsProperties#cacheTtl() 60 secondes} dans Valkey, une entrée par boutique et par
 * période : les mêmes chiffres sont relus à chaque rechargement de l'écran. Pas d'invalidation, l'entrée expire
 * seule. Valkey en panne : on calcule en base, sans erreur.
 */
@Component
class StatsCache {

    private static final Logger LOG = LoggerFactory.getLogger(StatsCache.class);

    private final StringRedisTemplate redis;
    private final StatsProperties properties;
    private final JsonMapper json = JsonMapper.builder().build();

    StatsCache(StringRedisTemplate redis, StatsProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    Optional<StatsResponse> get(UUID shopId, StatsPeriod period) {
        try {
            String value = redis.opsForValue().get(key(shopId, period));
            return value == null ? Optional.empty() : Optional.of(json.readValue(value, StatsResponse.class));
        } catch (RuntimeException e) {
            LOG.warn("Statistiques non lues dans le cache : {}", e.toString());
            return Optional.empty();
        }
    }

    void put(UUID shopId, StatsPeriod period, StatsResponse response) {
        try {
            redis.opsForValue().set(key(shopId, period), json.writeValueAsString(response), properties.cacheTtl());
        } catch (RuntimeException e) {
            LOG.warn("Statistiques non gardées dans le cache : {}", e.toString());
        }
    }

    static String key(UUID shopId, StatsPeriod period) {
        return "commerce:stats:" + shopId + ":" + period.from() + ":" + period.to() + ":" + period.granularity();
    }
}
