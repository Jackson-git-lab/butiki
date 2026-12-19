package ci.butiki.identity.mfa;

import ci.butiki.identity.mfa.MfaRejectedException.Reason;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Blocage progressif des codes faux d'un compte. Même principe que celui des codes à usage unique : au bout de
 * {@code max-attempts} codes faux, plus aucun essai pendant 15 min, puis 30 min, 1 h… jusqu'à 24 h. Les codes TOTP
 * et les codes de secours partagent le même compteur : alterner ne donne pas d'essais en plus.
 *
 * <pre>
 * mfa:attempts:{compte}   codes faux                  durée du premier blocage
 * mfa:lock:{compte}       présent = bloqué             durée du blocage en cours
 * mfa:locks:{compte}      blocages déjà subis          plafond du blocage
 * </pre>
 *
 * <p>Si Valkey ne répond pas, tout est refusé ({@link Reason#UNAVAILABLE}) : sans compteur, un robot essaierait
 * des codes sans limite.
 */
@Component
class Lockouts {

    /** Code faux enregistré : essais restants, ou durée du blocage qu'il vient de déclencher. */
    record Failure(int remainingAttempts, Duration lockedFor) {

        boolean locked() {
            return lockedFor != null;
        }
    }

    private final StringRedisTemplate redis;
    private final MfaProperties properties;

    Lockouts(StringRedisTemplate redis, MfaProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    static String key(String kind, UUID accountId) {
        return "mfa:" + kind + ":" + accountId;
    }

    /** Refuse si le compte est bloqué. */
    void requireOpen(UUID accountId) {
        Duration locked = guarded(() -> remaining(key("lock", accountId)));
        if (locked != null) {
            throw MfaRejectedException.locked(locked);
        }
    }

    /** Compte un code faux ; au {@code max-attempts}-ième, bloque le compte. */
    Failure recordFailure(UUID accountId) {
        return guarded(() -> {
            long attempts = increment(key("attempts", accountId), properties.lockDuration());
            if (attempts < properties.maxAttempts()) {
                return new Failure((int) (properties.maxAttempts() - attempts), null);
            }
            long locks = increment(key("locks", accountId), properties.maxLockDuration());
            Duration duration = properties.lockDuration(locks);
            redis.opsForValue().set(key("lock", accountId), "1", duration);
            redis.delete(key("attempts", accountId));
            return new Failure(0, duration);
        });
    }

    /** Fin des codes faux après un code juste. */
    void clearAttempts(UUID accountId) {
        guarded(() -> redis.delete(key("attempts", accountId)));
    }

    /** Efface tout : essais, blocage et blocages passés (réinitialisation par le support, tests). */
    void reset(UUID accountId) {
        guarded(() ->
                redis.delete(List.of(key("attempts", accountId), key("lock", accountId), key("locks", accountId))));
    }

    /** {@code SET NX EX} avant l'{@code INCR} : la clé expire même si le service s'arrête entre les deux. */
    private long increment(String key, Duration window) {
        redis.opsForValue().setIfAbsent(key, "0", window);
        Long value = redis.opsForValue().increment(key);
        return value == null ? 0 : value;
    }

    private Duration remaining(String key) {
        Long millis = redis.getExpire(key, TimeUnit.MILLISECONDS);
        return millis == null || millis < 0 ? null : Duration.ofMillis(millis);
    }

    private static <T> T guarded(java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (DataAccessException e) {
            throw MfaRejectedException.of(Reason.UNAVAILABLE);
        }
    }
}
