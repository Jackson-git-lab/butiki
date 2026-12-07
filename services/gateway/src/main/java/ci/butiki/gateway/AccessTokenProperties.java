package ci.butiki.gateway;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Vérification des jetons d'accès par la passerelle ({@code butiki.gateway.access-token}).
 *
 * @param jwkSetUri clés publiques d'Identité
 * @param issuer valeur attendue de {@code iss}
 * @param audience valeur attendue dans {@code aud}
 * @param uncheckedPaths chemins où le jeton n'est pas examiné (connexion, renouvellement, webhooks)
 */
@ConfigurationProperties("butiki.gateway.access-token")
public record AccessTokenProperties(String jwkSetUri, String issuer, String audience, List<String> uncheckedPaths) {

    public AccessTokenProperties {
        uncheckedPaths = uncheckedPaths == null ? List.of() : List.copyOf(uncheckedPaths);
    }
}
