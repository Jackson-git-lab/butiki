package ci.butiki.identity.privacy;

import java.time.Duration;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Passage obligé des exports de données personnelles : 5 par jour et par compte pour chaque partie (compte, commandes,
 * paiements), et un avis au titulaire. Les compteurs ne portent que l'identifiant du compte.
 */
@Component
public class ExportGate {

    /** Les trois parties d'un export, chacune servie par son service. */
    public enum Part {
        ACCOUNT,
        ORDERS,
        PAYMENTS
    }

    static final int PER_DAY = 5;
    static final Duration WINDOW = Duration.ofDays(1);
    /** Les parties d'un même export arrivent à quelques secondes d'écart : un seul avis pour elles. */
    static final Duration NOTICE_GROUP = Duration.ofMinutes(10);

    private final StringRedisTemplate redis;
    private final ExportNotices notices;

    ExportGate(StringRedisTemplate redis, ExportNotices notices) {
        this.redis = redis;
        this.notices = notices;
    }

    /**
     * Compte la demande et prévient le titulaire.
     *
     * @throws ExportLimitException plus de 5 demandes de cette partie en 24 h
     */
    public void open(UUID accountId, Part part) {
        String key = "privacy:export:" + part.name() + ":" + accountId;
        redis.opsForValue().setIfAbsent(key, "0", WINDOW);
        Long used = redis.opsForValue().increment(key);
        if (used == null || used > PER_DAY) {
            Long seconds = redis.getExpire(key);
            throw new ExportLimitException(seconds == null || seconds <= 0 ? WINDOW : Duration.ofSeconds(seconds));
        }
        boolean first =
                Boolean.TRUE.equals(redis.opsForValue().setIfAbsent("privacy:notice:" + accountId, "1", NOTICE_GROUP));
        // L'export commence toujours par le compte : un nouvel export est annoncé même juste après le précédent.
        if (first || part == Part.ACCOUNT) {
            notices.send(accountId);
        }
    }
}
