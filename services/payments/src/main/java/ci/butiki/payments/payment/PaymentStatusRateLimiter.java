package ci.butiki.payments.payment;

import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Freine l'énumération des liens de paiement, comme pour le suivi : au bout de {@value #MAX_MISSES} jetons inconnus en
 * une minute depuis une même adresse IP, les recherches suivantes sont refusées jusqu'à la fin de la minute. Le
 * compteur est dans Valkey ; s'il est en panne, les recherches passent.
 */
@Component
class PaymentStatusRateLimiter {

    static final int MAX_MISSES = 20;
    static final Duration WINDOW = Duration.ofMinutes(1);
    private static final Logger LOG = LoggerFactory.getLogger(PaymentStatusRateLimiter.class);

    private final StringRedisTemplate redis;

    PaymentStatusRateLimiter(StringRedisTemplate redis) {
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
            LOG.warn("Limite du statut de paiement non vérifiée, Valkey injoignable : {}", e.toString());
            return Optional.empty();
        }
    }

    /** Note un jeton inconnu. */
    void miss(String ip) {
        String key = key(ip);
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, WINDOW);
            }
        } catch (RuntimeException e) {
            LOG.warn("Échec non compté, Valkey injoignable : {}", e.toString());
        }
    }

    private static String key(String ip) {
        return "payments:status-miss:" + ip;
    }
}
