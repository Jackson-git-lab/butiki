package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.Country;
import java.time.Duration;
import java.time.Instant;

/**
 * Le paiement n'est indisponible que si le pays n'a pas de compte de paiement configuré : tout l'intervalle compte
 * alors, et la boutique n'est jamais mise en pause pour un impayé qu'elle ne pouvait pas régler. Les pannes en
 * cours d'exécution (circuit ouvert chez Paiements) s'ajouteront par une autre implémentation.
 */
class ConfiguredPaymentOutages implements PaymentOutages {

    private final SubscriptionProperties properties;

    ConfiguredPaymentOutages(SubscriptionProperties properties) {
        this.properties = properties;
    }

    @Override
    public Duration downtime(Country country, Instant from, Instant to) {
        if (properties.termsFor(country).isPresent() || !to.isAfter(from)) {
            return Duration.ZERO;
        }
        return Duration.between(from, to);
    }
}
