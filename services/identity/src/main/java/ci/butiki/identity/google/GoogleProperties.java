package ci.butiki.identity.google;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connexion Google ({@code butiki.google}). Sans {@code clientId}, elle est désactivée.
 *
 * @param clientId identifiant du client OAuth « Application Web » (console Google Cloud)
 * @param clientSecret secret de ce client ; jamais dans le dépôt
 * @param redirectUri adresse de retour telle que le voit le navigateur, déclarée à l'identique chez Google
 * @param authorizationUri page de connexion de Google
 * @param tokenUri échange du code contre les jetons
 * @param jwkSetUri clés publiques qui signent les jetons d'identité
 * @param issuer émetteur attendu dans les jetons d'identité ({@code iss})
 * @param stateTtl temps laissé pour se connecter chez Google
 */
@ConfigurationProperties("butiki.google")
public record GoogleProperties(
        String clientId,
        String clientSecret,
        String redirectUri,
        String authorizationUri,
        String tokenUri,
        String jwkSetUri,
        String issuer,
        Duration stateTtl) {

    /** Chemin du retour vu par le navigateur ({@code /api/auth/google/callback} derrière le proxy). */
    public String callbackPath() {
        return URI.create(redirectUri).getRawPath();
    }

    boolean enabled() {
        return clientId != null && !clientId.isBlank();
    }
}
