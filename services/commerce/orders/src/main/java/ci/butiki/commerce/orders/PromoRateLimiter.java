package ci.butiki.commerce.orders;

import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponseException;

/**
 * Freine la recherche de codes promo par essais : au-delà de {@value #MAX_DISTINCT_CODES} codes différents en une
 * minute, depuis une même adresse IP et pour une même boutique (son adresse, la même au panier et à la commande), les suivants sont refusés jusqu'à la fin de la minute.
 * Redonner le même code ne compte pas : un client qui recharge son panier n'est jamais gêné. Le compteur est un
 * ensemble dans Valkey, qui s'efface avec la minute ; s'il est en panne, les codes passent : mieux vaut un essai de
 * trop qu'une boutique fermée.
 */
@Component
class PromoRateLimiter {

    static final int MAX_DISTINCT_CODES = 10;
    static final Duration WINDOW = Duration.ofMinutes(1);
    private static final Logger LOG = LoggerFactory.getLogger(PromoRateLimiter.class);

    private final StringRedisTemplate redis;

    PromoRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Réponse 429 {@code promo.too-many}, avec {@code Retry-After}. */
    static ErrorResponseException tooMany(Duration retryAfter) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
        problem.setTitle("Trop d'essais de codes promo");
        problem.setProperty("code", "promo.too-many");
        var refusal = new ErrorResponseException(HttpStatus.TOO_MANY_REQUESTS, problem, null);
        refusal.getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter.toSeconds()));
        refusal.getHeaders().setCacheControl(CacheControl.noStore());
        return refusal;
    }

    /** Note un code essayé ; renvoie dans combien de temps réessayer si l'adresse a épuisé ses essais, vide sinon. */
    Optional<Duration> acquire(String shopSlug, String ip, String code) {
        String key = "commerce:promo-try:" + shopSlug + ":" + ip;
        try {
            var set = redis.opsForSet();
            Long added = set.add(key, code);
            Long size = set.size(key);
            Long remaining = redis.getExpire(key);
            if (remaining == null || remaining < 0) {
                // Premier essai de la minute, ou échéance perdue : on la pose pour que l'ensemble ne vive pas toujours.
                redis.expire(key, WINDOW);
                remaining = WINDOW.toSeconds();
            }
            if (size == null || size <= MAX_DISTINCT_CODES) {
                return Optional.empty();
            }
            if (added != null && added > 0) {
                // Le code qui a fait déborder n'est pas retenu : il ne bloque pas la réponse suivante pour rien.
                set.remove(key, code);
            }
            return Optional.of(Duration.ofSeconds(Math.max(remaining, 1)));
        } catch (RuntimeException e) {
            LOG.warn("Limite des codes promo non vérifiée, Valkey injoignable : {}", e.toString());
            return Optional.empty();
        }
    }
}
