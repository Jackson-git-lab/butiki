package ci.butiki.identity.session;

import ci.butiki.identity.token.JwtProperties;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Comptes dont les droits viennent de changer, dans Valkey, lus par la passerelle : leurs jetons d'accès émis
 * jusque-là sont refusés et le front les renouvelle. Les sessions restent ouvertes : un employé retiré d'une boutique
 * n'est pas déconnecté de la sienne.
 *
 * <pre>
 * auth:tokens-stale:{accountId}   instant du changement, en secondes   durée de vie d'un jeton d'accès
 * </pre>
 */
@Component
public class StaleTokens {

    static final String PREFIX = "auth:tokens-stale:";

    private static final Logger log = LoggerFactory.getLogger(StaleTokens.class);

    private final StringRedisTemplate redis;
    private final JwtProperties jwt;
    private final Clock clock;

    StaleTokens(StringRedisTemplate redis, JwtProperties jwt, Clock clock) {
        this.redis = redis;
        this.jwt = jwt;
        this.clock = clock;
    }

    /**
     * À appeler <b>après le commit</b> du changement de droits : avant, un renouvellement pourrait encore lire les
     * anciens et émettre un jeton plus récent que cette date.
     *
     * @return {@code false} si Valkey n'a pas répondu : les anciens jetons vivent alors jusqu'à leur expiration
     */
    public boolean mark(UUID accountId) {
        try {
            redis.opsForValue()
                    .set(PREFIX + accountId, Long.toString(clock.instant().getEpochSecond()), jwt.accessTokenTtl());
            return true;
        } catch (DataAccessException e) {
            log.warn("Jetons du compte {} non périmés : {}", accountId, e.getMessage());
            return false;
        }
    }
}
