package ci.butiki.commerce.orders;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Limite les commandes d'un même numéro de téléphone dans une même boutique : 5 par heure. Un invité n'a pas de
 * compte à bloquer, le numéro est donc la seule trace d'un même acheteur. Le compteur est dans Valkey ; s'il est
 * en panne, les commandes passent : mieux vaut une commande de trop qu'une boutique fermée.
 */
@Component
class OrderRateLimiter {

    static final int MAX_PER_WINDOW = 5;
    static final Duration WINDOW = Duration.ofHours(1);
    private static final Logger LOG = LoggerFactory.getLogger(OrderRateLimiter.class);

    private final StringRedisTemplate redis;

    OrderRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Compte une commande ; renvoie dans combien de temps réessayer si la limite est dépassée. */
    Optional<Duration> acquire(UUID shopId, String phone) {
        String key = "commerce:order-rate:" + shopId + ":" + phone;
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, WINDOW);
            }
            if (count == null || count <= MAX_PER_WINDOW) {
                return Optional.empty();
            }
            Long remaining = redis.getExpire(key);
            if (remaining == null || remaining < 0) {
                // Compteur sans échéance (expire perdu) : on le repose pour qu'il ne bloque pas pour toujours.
                redis.expire(key, WINDOW);
                remaining = WINDOW.toSeconds();
            }
            return Optional.of(Duration.ofSeconds(Math.max(remaining, 1)));
        } catch (RuntimeException e) {
            LOG.warn("Limite de commandes non vérifiée, Valkey injoignable : {}", e.toString());
            return Optional.empty();
        }
    }
}
