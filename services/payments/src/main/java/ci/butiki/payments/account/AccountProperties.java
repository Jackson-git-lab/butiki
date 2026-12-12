package ci.butiki.payments.account;

import java.net.URI;
import java.time.Duration;
import java.util.Currency;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Réglages du compte de paiement ({@code butiki.payments.*}).
 *
 * @param online pays où le paiement en ligne est ouvert ; un pays absent n'a que le paiement à la livraison
 * @param commerceUrl adresse de Commerce
 * @param account parcours d'inscription
 */
@ConfigurationProperties("butiki.payments")
record AccountProperties(
        @DefaultValue Map<String, Country> online,
        @DefaultValue("http://localhost:8082") URI commerceUrl,
        @DefaultValue Account account) {

    AccountProperties {
        online.forEach((code, country) -> {
            String expected = Currency.getInstance(Locale.of("", code)).getCurrencyCode();
            if (!expected.equals(country.currency())) {
                throw new IllegalStateException("butiki.payments.online." + code + ".currency doit être " + expected);
            }
        });
    }

    /**
     * @param feeCatalogId catalogue de frais Jèko à assigner aux marchands de ce pays
     * @param currency devise du pays ; une autre bloque le démarrage
     */
    record Country(
            @DefaultValue("") String feeCatalogId,
            @DefaultValue("") String currency) {}

    /**
     * @param returnUrl page du back-office où Jèko renvoie le commerçant après sa vérification (HTTPS)
     * @param webhookUrl adresse publique des webhooks, suivie de l'identifiant de la boutique (HTTPS)
     * @param checkInterval délai entre deux lectures d'une vérification en cours
     * @param checkFor durée pendant laquelle une vérification est relue
     * @param refreshAfter âge au-delà duquel la lecture du compte relit la vérification
     * @param lease réservation d'une ligne pendant les appels à Jèko
     */
    record Account(
            @DefaultValue("https://pro.butiki.ci/paiements") URI returnUrl,

            @DefaultValue("https://api.butiki.ci/webhooks/jeko")
            URI webhookUrl,

            @DefaultValue("10m") Duration checkInterval,
            @DefaultValue("7d") Duration checkFor,
            @DefaultValue("10s") Duration refreshAfter,
            @DefaultValue("2m") Duration lease) {}
}
