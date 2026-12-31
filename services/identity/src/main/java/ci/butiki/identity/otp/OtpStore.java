package ci.butiki.identity.otp;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * État des codes dans Valkey. Toutes les clés expirent seules ; aucune ne contient le numéro, l'adresse e-mail ni
 * le code en clair (seulement leurs empreintes, voir {@link OtpHasher}). {@code {adresse}} désigne l'empreinte d'un
 * numéro ou d'une adresse e-mail ; les clés de blocage existent aussi pour le couple {@code {adresse}:{ip}}.
 *
 * <pre>
 * otp:code:{adresse}        empreinte du code en cours           durée de vie du code
 * otp:attempts:{adresse}    codes faux                           durée du premier blocage
 * otp:lock:{adresse}        présent = bloqué                      durée du blocage en cours
 * otp:locks:{adresse}       blocages déjà subis                   plafond du blocage
 * otp:resend:{adresse}      présent = renvoi trop tôt             délai de renvoi
 * otp:sends:{adresse|ip}    envois                                fenêtre
 * otp:verifications:{ip}    vérifications                         fenêtre
 * </pre>
 */
@Component
class OtpStore {

    private final StringRedisTemplate redis;

    OtpStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    static String key(String kind, String id) {
        return "otp:" + kind + ":" + id;
    }

    void saveCode(String addressKey, String codeHash, Duration ttl) {
        redis.opsForValue().set(key("code", addressKey), codeHash, ttl);
    }

    String code(String addressKey) {
        return redis.opsForValue().get(key("code", addressKey));
    }

    /** Consomme le code : un seul appelant obtient {@code true}, même si deux vérifications arrivent ensemble. */
    boolean consumeCode(String addressKey) {
        return Boolean.TRUE.equals(redis.delete(key("code", addressKey)));
    }

    /** Démarre le délai de renvoi ; {@code false} s'il court déjà. */
    boolean startResendDelay(String addressKey, Duration delay) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key("resend", addressKey), "1", delay));
    }

    void lock(String addressKey, Duration duration) {
        redis.opsForValue().set(key("lock", addressKey), "1", duration);
        redis.delete(List.of(key("code", addressKey), key("attempts", addressKey)));
    }

    /** Fin des codes faux après une connexion réussie. */
    void clearAttempts(String addressKey) {
        redis.delete(key("attempts", addressKey));
    }

    /**
     * Incrémente un compteur qui expire au bout de {@code window} après sa création. Le {@code SET NX EX} avant
     * l'{@code INCR} garantit l'expiration même si le service s'arrête entre deux commandes.
     */
    long increment(String key, Duration window) {
        redis.opsForValue().setIfAbsent(key, "0", window);
        Long value = redis.opsForValue().increment(key);
        return value == null ? 0 : value;
    }

    /** Temps restant avant l'expiration de la clé, ou {@code null} si elle n'existe pas. */
    Duration remaining(String key) {
        Long millis = redis.getExpire(key, TimeUnit.MILLISECONDS);
        return millis == null || millis < 0 ? null : Duration.ofMillis(millis);
    }
}
