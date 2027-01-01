package ci.butiki.commerce.shop;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Contrôles DNS demandés par un commerçant : {@value #MAX_CHECKS} par heure et par boutique. Si Valkey est en panne,
 * les contrôles passent : ils sont réservés au propriétaire et ne coûtent que quelques questions DNS.
 */
@Component
class DomainCheckLimiter {

    static final int MAX_CHECKS = 10;
    static final Duration WINDOW = Duration.ofHours(1);
    private static final Logger LOG = LoggerFactory.getLogger(DomainCheckLimiter.class);

    private final StringRedisTemplate redis;

    DomainCheckLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Note un contrôle ; renvoie dans combien de temps réessayer si la boutique a épuisé les siens, vide sinon. */
    Optional<Duration> acquire(UUID shopId) {
        String key = "commerce:domain-check:" + shopId;
        try {
            Long count = redis.opsForValue().increment(key);
            Long remaining = redis.getExpire(key);
            if (remaining == null || remaining < 0) {
                redis.expire(key, WINDOW);
                remaining = WINDOW.toSeconds();
            }
            if (count == null || count <= MAX_CHECKS) {
                return Optional.empty();
            }
            return Optional.of(Duration.ofSeconds(Math.max(remaining, 1)));
        } catch (RuntimeException e) {
            LOG.warn("Limite des contrôles de domaine non vérifiée, Valkey injoignable : {}", e.toString());
            return Optional.empty();
        }
    }
}
