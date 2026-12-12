package ci.butiki.notifications.sms;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.context.properties.bind.Name;

/**
 * Réglages des SMS ({@code butiki.sms.*}).
 *
 * @param defaultProvider fournisseur des pays sans route ; {@code none} : pas de SMS
 * @param routes pays (ISO 3166-1 alpha-2) → fournisseur ({@code journal}, {@code orange-ci} ou {@code none})
 * @param senderName nom d'expéditeur affiché : alphanumérique, 11 caractères au plus
 * @param orangeCi API SMS d'Orange Côte d'Ivoire (docs/prestataires.md)
 */
@ConfigurationProperties("butiki.sms")
record SmsProperties(
        @Name("default") @DefaultValue("journal") String defaultProvider,
        @DefaultValue Map<String, String> routes,
        @DefaultValue("Butiki") String senderName,
        @DefaultValue OrangeCi orangeCi) {

    /**
     * @param enabled faux : l'adaptateur n'est pas créé (aucune clé nécessaire)
     * @param clientId identifiant du client OAuth (console Orange Développeur)
     * @param clientSecret secret du client OAuth
     * @param senderAddress numéro d'envoi de l'offre, ex. {@code +2250000}
     * @param baseUrl racine de l'API
     * @param ratePerSecond SMS par seconde que l'offre autorise, pour cette instance
     * @param connectTimeout attente maximale de la connexion
     * @param readTimeout attente maximale de la réponse
     */
    record OrangeCi(
            @DefaultValue("false") boolean enabled,
            @DefaultValue("") String clientId,
            @DefaultValue("") String clientSecret,
            @DefaultValue("") String senderAddress,
            @DefaultValue("https://api.orange.com") String baseUrl,
            @DefaultValue("5") int ratePerSecond,
            @DefaultValue("2s") Duration connectTimeout,
            @DefaultValue("5s") Duration readTimeout) {}
}
