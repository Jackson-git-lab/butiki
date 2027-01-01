package ci.butiki.commerce.platform;

import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tableau de bord gardé cinq minutes dans Valkey : ses requêtes parcourent toutes les boutiques. Pas d'invalidation,
 * l'entrée expire seule. Valkey en panne : on calcule en base, sans erreur.
 */
@Component
class OverviewCache {

    static final String KEY = "commerce:admin:overview";
    static final Duration TTL = Duration.ofMinutes(5);

    private static final Logger LOG = LoggerFactory.getLogger(OverviewCache.class);

    private final StringRedisTemplate redis;
    private final JsonMapper json = JsonMapper.builder().build();

    OverviewCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    Optional<AdminOverview> get() {
        try {
            String value = redis.opsForValue().get(KEY);
            return value == null ? Optional.empty() : Optional.of(json.readValue(value, AdminOverview.class));
        } catch (RuntimeException e) {
            LOG.warn("Tableau de bord non lu dans le cache : {}", e.toString());
            return Optional.empty();
        }
    }

    void put(AdminOverview overview) {
        try {
            redis.opsForValue().set(KEY, json.writeValueAsString(overview), TTL);
        } catch (RuntimeException e) {
            LOG.warn("Tableau de bord non gardé dans le cache : {}", e.toString());
        }
    }
}
