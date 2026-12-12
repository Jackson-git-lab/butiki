package ci.butiki.payments.payment;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Demandes de paiement ({@code butiki.payments.*}).
 *
 * @param online limites par pays ouvert au paiement en ligne
 * @param linkKey clé des jetons de paiement, la même que celle de Commerce
 * @param request suivi des demandes
 */
@ConfigurationProperties("butiki.payments")
record PaymentProperties(
        @DefaultValue Map<String, Limits> online,
        @DefaultValue("dev-seulement-a-remplacer") String linkKey,
        @DefaultValue Request request) {

    PaymentProperties {
        online.forEach((country, limits) -> {
            if (!isRate(limits.maxCollectionRateBps()) || !isRate(limits.maxPayoutRateBps())) {
                throw new IllegalStateException("butiki.payments.online." + country
                        + " : max-collection-rate-bps et max-payout-rate-bps attendus, de 0 à 9999");
            }
        });
    }

    private static boolean isRate(Integer rate) {
        return rate != null && rate >= 0 && rate < 10_000;
    }

    /**
     * @param currency devise des paiements du pays
     * @param maxCollectionRateBps plus haut taux d'encaissement accepté d'une commande, en points de base
     * @param maxPayoutRateBps plus haut taux de reversement accepté
     */
    record Limits(String currency, Integer maxCollectionRateBps, Integer maxPayoutRateBps) {}

    /**
     * @param returnUrl page de la vitrine où le client revient ; {@code {host}} et {@code {token}} sont remplacés
     * @param deadlineMargin avance de l'échéance sur la fin de la réservation du stock
     * @param checkInterval délai entre deux lectures d'un paiement ouvert, puis {@code slowCheckInterval}
     * @param fastFor durée des lectures rapprochées
     * @param retryDelay délai avant de renvoyer une première fois une demande restée sans réponse
     * @param staleAfter âge de la dernière lecture au-delà duquel le statut public relit le paiement
     * @param lateChecks délais successifs des lectures après l'échéance ; ensuite le paiement est abandonné
     * @param lease réservation d'une ligne pendant les appels à Jèko
     * @param maxAttempts nombre d'essais de paiement d'une commande
     * @param payerNumberRetention durée de conservation du numéro du payeur
     */
    record Request(
            @DefaultValue("https://{host}/paiement/{token}") String returnUrl,
            @DefaultValue("1m") Duration deadlineMargin,
            @DefaultValue("20s") Duration checkInterval,
            @DefaultValue("60s") Duration slowCheckInterval,
            @DefaultValue("5m") Duration fastFor,
            @DefaultValue("5s") Duration retryDelay,
            @DefaultValue("10s") Duration staleAfter,
            @DefaultValue({"5m", "15m", "1h", "6h", "24h"}) List<Duration> lateChecks,
            @DefaultValue("1m") Duration lease,
            @DefaultValue("10") int maxAttempts,
            @DefaultValue("90d") Duration payerNumberRetention) {}

    @Override
    public String toString() {
        return "PaymentProperties[online=" + online + "]";
    }
}
