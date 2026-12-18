package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.payment.OnlineCharge;
import ci.butiki.commerce.payment.PaymentFees;
import ci.butiki.commerce.tenancy.Country;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Réglages des abonnements ({@code butiki.subscriptions}). Une configuration incohérente empêche le démarrage.
 *
 * @param trialDays durée de l'essai gratuit
 * @param graceDays jours pendant lesquels une boutique reste en ligne après l'échéance
 * @param renewalLeadDays jours avant la fin de la période où l'échéance du renouvellement s'ouvre (J-5)
 * @param paymentLinkKey clé des jetons de paiement : la même que dans Paiements ({@code PAYMENT_LINK_KEY})
 * @param renewalLinkKey clé de signature des liens de renouvellement ({@code RENEWAL_LINK_KEY})
 * @param payment conditions du paiement d'abonnement par pays ; un pays absent ne peut pas payer en ligne
 */
@ConfigurationProperties("butiki.subscriptions")
record SubscriptionProperties(
        @DefaultValue("14") int trialDays,
        @DefaultValue("7") int graceDays,
        @DefaultValue("5") int renewalLeadDays,
        @DefaultValue("dev-seulement-a-remplacer") String paymentLinkKey,
        @DefaultValue("dev-seulement-a-remplacer") String renewalLinkKey,
        @DefaultValue Map<Country, Terms> payment) {

    SubscriptionProperties {
        if (trialDays < 0 || graceDays < 0 || renewalLeadDays < 0) {
            throw new IllegalStateException("butiki.subscriptions : durées négatives");
        }
        if (paymentLinkKey.isBlank() || renewalLinkKey.isBlank()) {
            throw new IllegalStateException("butiki.subscriptions : clés de lien vides");
        }
        payment.forEach((country, terms) -> {
            if (!country.currency().getCurrencyCode().equals(terms.currency())) {
                throw new IllegalStateException("butiki.subscriptions.payment." + country + ".currency doit être "
                        + country.currency().getCurrencyCode());
            }
        });
    }

    /**
     * Les taux sont en points de base (1 % = 100), les montants en unités mineures de la devise.
     *
     * @param collectionRateBps taux d'encaissement du compte de Butiki
     * @param payoutRateBps taux du virement quotidien vers Butiki
     */
    record Terms(String currency, int collectionRateBps, int payoutRateBps, long minAmount, long maxAmount) {

        Terms {
            if (collectionRateBps < 0
                    || collectionRateBps >= PaymentFees.BASIS_POINTS
                    || payoutRateBps < 0
                    || payoutRateBps >= PaymentFees.BASIS_POINTS) {
                throw new IllegalStateException("Abonnement : taux hors de 0 à 9999 points de base");
            }
            if (minAmount <= 0 || maxAmount < minAmount) {
                throw new IllegalStateException("Abonnement : montants minimum et maximum incohérents");
            }
        }

        /** Frais et total pour un prix donné ; vide si le total sort des montants acceptés. */
        Optional<OnlineCharge> charge(long price) {
            long gross = PaymentFees.gross(price, collectionRateBps, payoutRateBps);
            if (gross < minAmount || gross > maxAmount) {
                return Optional.empty();
            }
            return Optional.of(new OnlineCharge(gross - price, gross, collectionRateBps, payoutRateBps));
        }
    }

    Optional<Terms> termsFor(Country country) {
        return Optional.ofNullable(payment.get(country));
    }
}
