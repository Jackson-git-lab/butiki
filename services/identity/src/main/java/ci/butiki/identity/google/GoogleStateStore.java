package ci.butiki.identity.google;

import java.time.Duration;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Ce qu'il faut retrouver au retour de Google, rangé dans Valkey sous {@code oauth:google:state:{state}} : le nonce,
 * le vérificateur PKCE et la page où renvoyer l'utilisateur. Lu une seule fois ({@code GETDEL}).
 */
@Component
class GoogleStateStore {

    record Pending(String nonce, String codeVerifier, String returnPath) {}

    private final StringRedisTemplate redis;

    GoogleStateStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    static String key(String state) {
        return "oauth:google:state:" + state;
    }

    void save(String state, Pending pending, Duration ttl) {
        redis.opsForValue()
                .set(key(state), pending.nonce() + "\n" + pending.codeVerifier() + "\n" + pending.returnPath(), ttl);
    }

    /** Consomme l'état : un deuxième retour avec le même {@code state} ne trouve plus rien. */
    Optional<Pending> take(String state) {
        String value = redis.opsForValue().getAndDelete(key(state));
        if (value == null) {
            return Optional.empty();
        }
        String[] parts = value.split("\n", 3);
        return Optional.of(new Pending(parts[0], parts[1], parts[2]));
    }
}
