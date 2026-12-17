package ci.butiki.payments.payment;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Paiement des abonnements ({@code butiki.payments.subscription.*}).
 *
 * @param returnUrl page du back-office où Jèko renvoie le commerçant, en HTTPS ; {@code {token}} est remplacé. Elle
 *     ne dépend pas de la boutique, et la page interroge le statut sans croire l'adresse
 * @param window durée pendant laquelle une demande d'abonnement peut être payée (rien à protéger : pas de stock)
 */
@ConfigurationProperties("butiki.payments.subscription")
record SubscriptionProperties(
        @DefaultValue("https://pro.butiki.ci/r/retour?t={token}")
        String returnUrl,

        @DefaultValue("30m") Duration window) {

    SubscriptionProperties {
        URI uri = URI.create(returnUrl.replace("{token}", "x"));
        if (!"https".equals(uri.getScheme()) || uri.getHost() == null || !returnUrl.contains("{token}")) {
            throw new IllegalStateException(
                    "butiki.payments.subscription.return-url : adresse HTTPS contenant {token} attendue");
        }
        if (window.isZero() || window.isNegative()) {
            throw new IllegalStateException("butiki.payments.subscription.window : durée positive attendue");
        }
    }

    /** Domaine du back-office, donné comme domaine de la demande. */
    String host() {
        return URI.create(returnUrl.replace("{token}", "x")).getHost();
    }
}
