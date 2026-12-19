package ci.butiki.identity.mfa;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Clés maîtres du chiffrement des secrets TOTP ({@code butiki.identity.secrets.*}). Elles viennent de
 * l'environnement ({@code IDENTITY_SECRETS_KEY_<version>}), jamais de la base.
 *
 * @param activeVersion version de la clé qui chiffre les nouvelles valeurs
 * @param keys version → clé de 32 octets en base64 ; les anciennes restent le temps de rechiffrer
 */
@ConfigurationProperties("butiki.identity.secrets")
record SecretsProperties(
        @DefaultValue("1") int activeVersion, @DefaultValue Map<Integer, String> keys) {

    @Override
    public String toString() {
        return "SecretsProperties[activeVersion=" + activeVersion + ", versions=" + keys.keySet() + "]";
    }
}
