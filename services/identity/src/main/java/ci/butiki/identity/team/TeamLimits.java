package ci.butiki.identity.team;

import ci.butiki.identity.team.TeamRejectedException.Reason;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Limites de débit de l'équipe, comptées dans Valkey par fenêtre d'une heure. Les clés ne portent ni adresse e-mail,
 * ni numéro, ni jeton.
 *
 * <pre>
 * team:sends:{shopId}       invitations et renvois d'une boutique
 * team:previews:{ip}        lectures d'un lien
 * team:accepts:{accountId}  essais d'acceptation
 * </pre>
 */
@Component
class TeamLimits {

    private static final Duration WINDOW = Duration.ofHours(1);

    private final StringRedisTemplate redis;
    private final TeamProperties properties;

    TeamLimits(StringRedisTemplate redis, TeamProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    void countSend(UUID shopId) {
        count("team:sends:" + shopId, properties.invitationsPerHour());
    }

    void countPreview(String clientIp) {
        count("team:previews:" + clientIp, properties.previewsPerHour());
    }

    void countAcceptance(UUID accountId) {
        count("team:accepts:" + accountId, properties.acceptancesPerHour());
    }

    /** Le {@code SET NX EX} avant l'{@code INCR} garantit l'expiration du compteur. */
    private void count(String key, long max) {
        redis.opsForValue().setIfAbsent(key, "0", WINDOW);
        Long value = redis.opsForValue().increment(key);
        if (value != null && value > max) {
            Long seconds = redis.getExpire(key, TimeUnit.SECONDS);
            throw new TeamRejectedException(
                    Reason.TOO_MANY, seconds == null || seconds < 1 ? WINDOW : Duration.ofSeconds(seconds));
        }
    }
}
