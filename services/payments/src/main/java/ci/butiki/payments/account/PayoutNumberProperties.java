package ci.butiki.payments.account;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Changement du numéro de reversement ({@code butiki.payments.payout-number.*}).
 *
 * @param identityUrl adresse d'Identité, qui envoie le code et l'alerte
 * @param internalToken secret partagé des appels entre services, le même que {@code butiki.internal.token}
 * @param cancelUrl page du lien d'annulation, suivie de {@code #jeton} ; courte, elle part par SMS
 * @param hold retenue des reversements avant que le nouveau numéro s'applique
 * @param every délai minimal entre deux changements
 * @param recentLogin âge maximal de la connexion pour demander ou confirmer
 */
@ConfigurationProperties("butiki.payments.payout-number")
record PayoutNumberProperties(
        @DefaultValue("http://localhost:8081") URI identityUrl,
        @DefaultValue("dev-seulement-a-remplacer") String internalToken,
        @DefaultValue("https://pro.butiki.ci/n") URI cancelUrl,
        @DefaultValue("24h") Duration hold,
        @DefaultValue("7d") Duration every,
        @DefaultValue("10m") Duration recentLogin) {

    @Override
    public String toString() {
        return "PayoutNumberProperties[identityUrl=" + identityUrl + "]";
    }
}
