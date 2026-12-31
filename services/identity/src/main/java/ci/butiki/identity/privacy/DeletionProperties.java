package ci.butiki.identity.privacy;

import java.net.URI;
import java.time.Duration;
import java.time.Period;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Suppression des comptes ({@code butiki.privacy.*}).
 *
 * @param deletionEnabled faux par défaut : aucune demande n'est acceptée ni exécutée. La suppression est irréversible.
 * @param deletionDelay délai pendant lequel la personne peut annuler
 * @param deletionCancelUrl page d'annulation ; le jeton est ajouté dans le fragment, qui ne part pas vers le serveur
 * @param announcementInterval délai avant de redemander à Commerce tant que la suppression n'est pas faite
 * @param fingerprintRetention conservation des empreintes des contacts d'un commerçant banni
 * @param overdueAfter ancienneté à partir de laquelle une demande non aboutie déclenche une alerte
 */
@ConfigurationProperties("butiki.privacy")
record DeletionProperties(
        @DefaultValue("false") boolean deletionEnabled,
        @DefaultValue("7d") Duration deletionDelay,

        @DefaultValue("http://localhost:5174/annuler-suppression")
        URI deletionCancelUrl,

        @DefaultValue("1d") Duration announcementInterval,
        @DefaultValue("3y") Period fingerprintRetention,
        @DefaultValue("20d") Duration overdueAfter) {

    DeletionProperties {
        if (deletionDelay.isNegative()
                || announcementInterval.isNegative()
                || announcementInterval.isZero()
                || fingerprintRetention.isNegative()
                || fingerprintRetention.isZero()
                || overdueAfter.isNegative()
                || overdueAfter.isZero()) {
            throw new IllegalStateException("butiki.privacy : durées de suppression de compte incohérentes");
        }
    }
}
