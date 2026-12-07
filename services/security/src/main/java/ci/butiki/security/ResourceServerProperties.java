package ci.butiki.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages de la vérification des jetons ({@code butiki.security}).
 *
 * @param jwkSetUri adresse des clés publiques d'Identité (JWKS)
 * @param issuer valeur attendue de {@code iss}
 * @param audience valeur attendue dans {@code aud}
 * @param publicPaths chemins ouverts sans jeton, en plus de la santé, des métriques et de la documentation
 */
@ConfigurationProperties("butiki.security")
public record ResourceServerProperties(String jwkSetUri, String issuer, String audience, List<String> publicPaths) {

    public ResourceServerProperties {
        publicPaths = publicPaths == null ? List.of() : List.copyOf(publicPaths);
    }
}
