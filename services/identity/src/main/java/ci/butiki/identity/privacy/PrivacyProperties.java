package ci.butiki.identity.privacy;

import java.time.Duration;
import java.time.LocalDate;
import java.time.Period;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Durées de conservation des données personnelles ({@code butiki.privacy.*}).
 *
 * @param securityEventRetention conservation du journal de sécurité, au moins un an : la base refuse de supprimer avant
 * @param invitationNameRetention conservation du nom d'un invité après la fin de son invitation
 */
@ConfigurationProperties("butiki.privacy")
record PrivacyProperties(
        @DefaultValue("1y") Period securityEventRetention,
        @DefaultValue("30d") Duration invitationNameRetention) {

    PrivacyProperties {
        LocalDate reference = LocalDate.of(2001, 1, 1);
        if (reference.minus(securityEventRetention).isAfter(reference.minusYears(1))) {
            throw new IllegalStateException("butiki.privacy.security-event-retention : un an au moins");
        }
        if (invitationNameRetention.isNegative() || invitationNameRetention.isZero()) {
            throw new IllegalStateException("butiki.privacy.invitation-name-retention : durée positive attendue");
        }
    }
}
