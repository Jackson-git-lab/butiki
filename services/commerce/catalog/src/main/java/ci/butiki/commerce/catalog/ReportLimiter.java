package ci.butiki.commerce.catalog;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Signalements par adresse et par heure, comptés dans Valkey sous l'empreinte de l'adresse. Valkey en panne : tout passe. */
@Component
class ReportLimiter {

    static final Duration WINDOW = Duration.ofHours(1);
    private static final Logger LOG = LoggerFactory.getLogger(ReportLimiter.class);

    private final StringRedisTemplate redis;
    private final ReportProperties properties;

    ReportLimiter(StringRedisTemplate redis, ReportProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    /** Compte la demande ; faux si cette adresse a épuisé son heure. */
    boolean allows(String fingerprint) {
        String key = "commerce:report-rate:" + fingerprint;
        try {
            Long count = redis.opsForValue().increment(key);
            if (count == null) {
                return true;
            }
            if (count == 1) {
                redis.expire(key, WINDOW);
            }
            return count <= properties.perHour();
        } catch (RuntimeException e) {
            LOG.warn("Limite de signalement non vérifiée, Valkey injoignable : {}", e.toString());
            return true;
        }
    }
}
