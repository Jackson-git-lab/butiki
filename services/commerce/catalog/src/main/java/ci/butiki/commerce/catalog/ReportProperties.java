package ci.butiki.commerce.catalog;

import java.time.Period;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Signalements.
 *
 * @param perHour signalements pris en compte par adresse IP et par heure
 * @param retention conservation du commentaire et de l'empreinte après la décision, ou après l'envoi sans décision
 */
@ConfigurationProperties("butiki.reports")
record ReportProperties(
        @DefaultValue("5") int perHour, @DefaultValue("1y") Period retention) {

    ReportProperties {
        if (perHour < 1 || retention.isZero() || retention.isNegative()) {
            throw new IllegalArgumentException("butiki.reports : per-hour et retention doivent être positifs");
        }
    }
}
