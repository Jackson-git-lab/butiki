package ci.butiki.commerce.orders;

import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponseException;

/**
 * Limite les nouveaux paniers d'une même adresse IP, par heure ({@code butiki.carts.new-per-hour}, 100 par défaut),
 * pour qu'un robot ne remplisse pas Valkey. La marge est large parce que les abonnés d'un même opérateur mobile
 * partagent souvent une adresse. Modifier un panier déjà enregistré ne compte pas. Le compteur est dans Valkey ; s'il est en panne, les
 * paniers passent.
 */
@Component
class CartCreationLimiter {

    static final Duration WINDOW = Duration.ofHours(1);
    private static final Logger LOG = LoggerFactory.getLogger(CartCreationLimiter.class);

    private final StringRedisTemplate redis;

    private final int maxPerWindow;

    CartCreationLimiter(StringRedisTemplate redis, @Value("${butiki.carts.new-per-hour:100}") int maxPerWindow) {
        this.redis = redis;
        this.maxPerWindow = maxPerWindow;
    }

    /** Réponse 429 {@code cart.too-many}, avec {@code Retry-After}. */
    static ErrorResponseException tooMany(Duration retryAfter) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
        problem.setTitle("Trop de nouveaux paniers");
        problem.setProperty("code", "cart.too-many");
        var refusal = new ErrorResponseException(HttpStatus.TOO_MANY_REQUESTS, problem, null);
        refusal.getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter.toSeconds()));
        refusal.getHeaders().setCacheControl(CacheControl.noStore());
        return refusal;
    }

    /** Compte un nouveau panier ; renvoie dans combien de temps réessayer si la limite est dépassée. */
    Optional<Duration> acquire(String ip) {
        String key = "commerce:cart-new:" + ip;
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, WINDOW);
            }
            if (count == null || count <= maxPerWindow) {
                return Optional.empty();
            }
            Long remaining = redis.getExpire(key);
            if (remaining == null || remaining < 0) {
                // Compteur sans échéance (expire perdu) : on la repose pour qu'il ne bloque pas pour toujours.
                redis.expire(key, WINDOW);
                remaining = WINDOW.toSeconds();
            }
            return Optional.of(Duration.ofSeconds(Math.max(remaining, 1)));
        } catch (RuntimeException e) {
            LOG.warn("Limite de paniers non vérifiée, Valkey injoignable : {}", e.toString());
            return Optional.empty();
        }
    }
}
