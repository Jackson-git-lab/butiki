package ci.butiki.identity.session;

import ci.butiki.identity.token.JwtProperties;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Liste des sessions fermées, dans Valkey, lue par la passerelle.
 *
 * <p>Un jeton d'accès reste valable jusqu'à son expiration : sans cette liste, il servirait encore jusqu'à 15 min
 * après une déconnexion. Chaque entrée vit le temps de vie d'un jeton d'accès ; ensuite, tous les jetons de la session
 * ont expiré d'eux-mêmes et l'entrée ne sert plus.
 *
 * <pre>
 * auth:revoked-session:{sid}   présent = session fermée   durée de vie d'un jeton d'accès
 * </pre>
 */
@Component
class RevokedSessions {

    static final String PREFIX = "auth:revoked-session:";

    private final StringRedisTemplate redis;
    private final JwtProperties jwt;

    RevokedSessions(StringRedisTemplate redis, JwtProperties jwt) {
        this.redis = redis;
        this.jwt = jwt;
    }

    void add(UUID sessionId) {
        redis.opsForValue().set(PREFIX + sessionId, "1", jwt.accessTokenTtl());
    }
}
