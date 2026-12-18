package ci.butiki.commerce.subscriptions;

import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Freine l'énumération des liens de renouvellement : au bout de {@value #MAX_MISSES} liens inconnus ou sans période due
 * en une minute depuis une même adresse IP, les essais suivants sont refusés jusqu'à la fin de la minute. Seuls les
 * échecs comptent. Le compteur est dans Valkey ; s'il est en panne, les liens passent (un jeton signé ne se devine pas).
 */
@Component
class RenewalRateLimiter {

    static final int MAX_MISSES = 20;
    static final Duration WINDOW = Duration.ofMinutes(1);
    private static final Logger LOG = LoggerFactory.getLogger(RenewalRateLimiter.class);

    private final StringRedisTemplate redis;

    RenewalRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Dans combien de temps réessayer si cette adresse a épuisé ses échecs ; vide sinon. */
    Optional<Duration> blocked(String ip) {
        String key = key(ip);
        try {
            String value = redis.opsForValue().get(key);
            if (value == null || Long.parseLong(value) < MAX_MISSES) {
                return Optional.empty();
            }
            Long remaining = redis.getExpire(key);
            if (remaining == null || remaining < 0) {
                redis.expire(key, WINDOW);
                remaining = WINDOW.toSeconds();
            }
            return Optional.of(Duration.ofSeconds(Math.max(remaining, 1)));
        } catch (RuntimeException e) {
            LOG.warn("Limite des liens de renouvellement non vérifiée, Valkey injoignable : {}", e.toString());
            return Optional.empty();
        }
    }

    void miss(String ip) {
        String key = key(ip);
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, WINDOW);
            }
        } catch (RuntimeException e) {
            LOG.warn("Échec de lien de renouvellement non compté, Valkey injoignable : {}", e.toString());
        }
    }

    private static String key(String ip) {
        return "commerce:renewal-miss:" + ip;
    }
}
