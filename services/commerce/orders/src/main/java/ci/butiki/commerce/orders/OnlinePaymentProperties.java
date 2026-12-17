package ci.butiki.commerce.orders;

import ci.butiki.commerce.payment.OnlineCharge;
import ci.butiki.commerce.payment.PaymentFees;
import ci.butiki.commerce.tenancy.Country;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Paiement en ligne ({@code butiki.payments.*}). Une configuration incohérente empêche le démarrage.
 *
 * @param online conditions par pays ; un pays absent n'a que le paiement à la livraison
 * @param linkKey clé des jetons de paiement, la même que celle de Paiements
 * @param rootDomain domaine des vitrines : une boutique est servie sur {@code <adresse>.<domaine>}
 */
@ConfigurationProperties("butiki.payments")
record OnlinePaymentProperties(
        @DefaultValue Map<Country, Terms> online,
        @DefaultValue("dev-seulement-a-remplacer") String linkKey,
        @DefaultValue("butiki.ci") String rootDomain) {

    OnlinePaymentProperties {
        online.forEach((country, terms) -> {
            if (!country.currency().getCurrencyCode().equals(terms.currency())) {
                throw new IllegalStateException("butiki.payments.online." + country + ".currency doit être "
                        + country.currency().getCurrencyCode());
            }
        });
    }

    /**
     * Les taux sont en points de base (1 % = 100), les montants en unités mineures de la devise.
     *
     * @param collectionRateBps taux d'encaissement, commission de Butiki comprise
     * @param payoutRateBps taux du reversement au commerçant
     * @param minAmount plus petit montant payable en ligne, frais compris
     * @param maxAmount plus grand montant payable en ligne, frais compris
     */
    record Terms(
            List<PaymentMethod> methods,
            String currency,
            int collectionRateBps,
            int payoutRateBps,
            long minAmount,
            long maxAmount) {

        Terms {
            if (methods == null || methods.isEmpty() || !methods.stream().allMatch(PaymentMethod::isOnline)) {
                throw new IllegalStateException("Paiement en ligne : moyens de paiement en ligne attendus");
            }
            if (collectionRateBps < 0
                    || collectionRateBps >= PaymentFees.BASIS_POINTS
                    || payoutRateBps < 0
                    || payoutRateBps >= PaymentFees.BASIS_POINTS) {
                throw new IllegalStateException("Paiement en ligne : taux hors de 0 à 9999 points de base");
            }
            if (minAmount <= 0 || maxAmount < minAmount) {
                throw new IllegalStateException("Paiement en ligne : montants minimum et maximum incohérents");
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
}
