package ci.butiki.payments.account;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Comptes Jèko de Butiki, un par pays ({@code butiki.payments.platform.<pays>}). Ils encaissent les abonnements des
 * commerçants ; leurs secrets viennent des variables d'environnement chiffrées, jamais de la base.
 *
 * @param platform comptes par code pays
 */
@ConfigurationProperties("butiki.payments")
record PlatformProperties(@DefaultValue Map<String, Account> platform) {

    /**
     * @param currency devise encaissée
     * @param apiKeyId identifiant de la clé du magasin de Butiki
     * @param apiKey clé du magasin de Butiki
     * @param storeId magasin qui encaisse
     * @param webhookSecret secret de signature des webhooks reçus sur {@code /webhooks/jeko/platform/<pays>}
     * @param payoutNumber numéro Wave de Butiki, seule destination du virement quotidien
     * @param maxCollectionRateBps plus haut taux d'encaissement accepté, en points de base
     * @param maxPayoutRateBps plus haut taux de virement accepté
     */
    record Account(
            @DefaultValue("") String currency,
            @DefaultValue("") String apiKeyId,
            @DefaultValue("") String apiKey,
            @DefaultValue("") String storeId,
            @DefaultValue("") String webhookSecret,
            @DefaultValue("") String payoutNumber,
            @DefaultValue("0") int maxCollectionRateBps,
            @DefaultValue("0") int maxPayoutRateBps) {

        /** Aucun secret renseigné : le pays n'a pas de compte, et ne peut pas payer d'abonnement en ligne. */
        boolean absent() {
            return apiKeyId.isBlank()
                    && apiKey.isBlank()
                    && storeId.isBlank()
                    && webhookSecret.isBlank()
                    && payoutNumber.isBlank();
        }

        /** De quoi encaisser et lire les paiements. */
        boolean canCollect() {
            return !apiKeyId.isBlank() && !apiKey.isBlank() && !storeId.isBlank() && !webhookSecret.isBlank();
        }

        /** De quoi encaisser, et reverser vers Butiki. */
        boolean complete() {
            return canCollect()
                    && !payoutNumber.isBlank()
                    && currency.matches("[A-Z]{3}")
                    && isRate(maxCollectionRateBps)
                    && isRate(maxPayoutRateBps);
        }

        private static boolean isRate(int rate) {
            return rate >= 0 && rate < 10_000;
        }

        @Override
        public String toString() {
            return "Account[currency=" + currency + ", storeId=" + storeId + "]";
        }
    }

    @Override
    public String toString() {
        return "PlatformProperties[countries=" + platform.keySet() + "]";
    }
}
