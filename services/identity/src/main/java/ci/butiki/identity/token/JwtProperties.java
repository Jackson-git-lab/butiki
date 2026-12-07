package ci.butiki.identity.token;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages des jetons d'accès ({@code butiki.jwt}).
 *
 * @param issuer valeur de {@code iss}, vérifiée par la passerelle et les services
 * @param audience valeur de {@code aud}
 * @param accessTokenTtl durée de vie d'un jeton d'accès
 * @param signingKey clé privée RSA au format PEM (PKCS#8) ; vide = clé éphémère, en développement seulement
 * @param retiredPublicKeys clés publiques PEM des anciennes clés de signature, encore publiées dans le JWKS pendant
 *     une rotation
 */
@ConfigurationProperties("butiki.jwt")
public record JwtProperties(
        String issuer, String audience, Duration accessTokenTtl, String signingKey, List<String> retiredPublicKeys) {

    public JwtProperties {
        retiredPublicKeys = retiredPublicKeys == null ? List.of() : List.copyOf(retiredPublicKeys);
    }
}
