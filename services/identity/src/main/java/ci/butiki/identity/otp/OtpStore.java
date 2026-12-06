package ci.butiki.identity.otp;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * État des codes dans Valkey. Toutes les clés expirent seules ; aucune ne contient le numéro ni le code en clair
 * (seulement leurs empreintes, voir {@link OtpHasher}).
 *
 * <pre>
 * otp:code:{numéro}        empreinte du code en cours           durée de vie du code
 * otp:attempts:{numéro}    codes faux                           durée du blocage
 * otp:lock:{numéro}        présent = numéro bloqué               durée du blocage
 * otp:resend:{numéro}      présent = renvoi trop tôt             délai de renvoi
 * otp:sends:{numéro|ip}    envois                                fenêtre
 * otp:verifications:{ip}   vérifications                         fenêtre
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

    void saveCode(String phoneKey, String codeHash, Duration ttl) {
        redis.opsForValue().set(key("code", phoneKey), codeHash, ttl);
    }

    String code(String phoneKey) {
        return redis.opsForValue().get(key("code", phoneKey));
    }

    /** Consomme le code : un seul appelant obtient {@code true}, même si deux vérifications arrivent ensemble. */
    boolean consumeCode(String phoneKey) {
        return Boolean.TRUE.equals(redis.delete(key("code", phoneKey)));
    }

    /** Démarre le délai de renvoi ; {@code false} s'il court déjà. */
    boolean startResendDelay(String phoneKey, Duration delay) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key("resend", phoneKey), "1", delay));
    }

    void lock(String phoneKey, Duration duration) {
        redis.opsForValue().set(key("lock", phoneKey), "1", duration);
        redis.delete(List.of(key("code", phoneKey), key("attempts", phoneKey)));
    }

    /** Fin des compteurs d'un numéro après une connexion réussie. */
    void clearAttempts(String phoneKey) {
        redis.delete(key("attempts", phoneKey));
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
