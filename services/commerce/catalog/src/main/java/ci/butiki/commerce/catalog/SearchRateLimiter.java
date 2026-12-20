package ci.butiki.commerce.catalog;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Limite le débit de la recherche publique par adresse IP et par boutique : fenêtre fixe d'une minute dans Valkey,
 * chaque requête compte. La passerelle limite déjà le débit total par adresse ; celle-ci protège la base, où une
 * recherche coûte plus qu'une lecture. Valkey en panne : les requêtes passent.
 */
@Component
class SearchRateLimiter {

    static final Duration WINDOW = Duration.ofMinutes(1);
    private static final Logger LOG = LoggerFactory.getLogger(SearchRateLimiter.class);

    /** Ce qui est limité ; chaque usage a son compteur. */
    enum Kind {
        SEARCH,
        SUGGEST
    }

    private final StringRedisTemplate redis;
    private final SearchProperties properties;

    SearchRateLimiter(StringRedisTemplate redis, SearchProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    /** Compte la requête ; dans combien de temps réessayer si cette adresse a épuisé sa minute, sinon vide. */
    Optional<Duration> hit(Kind kind, UUID shopId, String ip) {
        int max = kind == Kind.SEARCH ? properties.searchPerMinute() : properties.suggestPerMinute();
        String key = "commerce:search-rate:" + kind.name().toLowerCase(java.util.Locale.ROOT) + ":" + shopId + ":" + ip;
        try {
            Long count = redis.opsForValue().increment(key);
            if (count == null) {
                return Optional.empty();
            }
            if (count == 1) {
                redis.expire(key, WINDOW);
            }
            if (count <= max) {
                return Optional.empty();
            }
            Long remaining = redis.getExpire(key);
            if (remaining == null || remaining < 0) {
                redis.expire(key, WINDOW);
                remaining = WINDOW.toSeconds();
            }
            return Optional.of(Duration.ofSeconds(Math.max(remaining, 1)));
        } catch (RuntimeException e) {
            LOG.warn("Limite de recherche non vérifiée, Valkey injoignable : {}", e.toString());
            return Optional.empty();
        }
    }
}
