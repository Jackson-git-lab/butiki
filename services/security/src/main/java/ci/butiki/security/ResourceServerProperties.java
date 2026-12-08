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
 * @param csrf protection contre les requêtes forgées depuis un autre site
 */
@ConfigurationProperties("butiki.security")
public record ResourceServerProperties(
        String jwkSetUri, String issuer, String audience, List<String> publicPaths, Csrf csrf) {

    public ResourceServerProperties {
        publicPaths = publicPaths == null ? List.of() : List.copyOf(publicPaths);
        csrf = csrf == null ? new Csrf(null, null, null) : csrf;
    }

    /**
     * Cookie {@code XSRF-TOKEN} et chemins dispensés.
     *
     * @param secure cookie envoyé seulement en HTTPS ({@code localhost} compte comme sûr)
     * @param domain domaine du cookie, le même que celui des cookies de session ; vide = l'hôte de l'API seulement
     * @param ignoredPaths chemins appelés par des serveurs et non par un navigateur (webhooks des prestataires)
     */
    public record Csrf(Boolean secure, String domain, List<String> ignoredPaths) {

        public Csrf {
            secure = secure == null || secure;
            ignoredPaths = ignoredPaths == null ? List.of() : List.copyOf(ignoredPaths);
        }
    }
}
