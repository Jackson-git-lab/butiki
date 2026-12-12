package ci.butiki.payments.secrets;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Clés maîtres du chiffrement des secrets ({@code butiki.payments.secrets.*}). Elles viennent de l'environnement,
 * jamais de la base.
 *
 * @param activeVersion version de la clé qui chiffre les nouvelles valeurs
 * @param keys version → clé de 32 octets en base64 ; les anciennes restent le temps de rechiffrer
 * @param hashKey clé de l'empreinte des numéros
 */
@ConfigurationProperties("butiki.payments.secrets")
record SecretsProperties(
        @DefaultValue("1") int activeVersion,
        @DefaultValue Map<Integer, String> keys,
        @DefaultValue("") String hashKey) {

    @Override
    public String toString() {
        return "SecretsProperties[activeVersion=" + activeVersion + ", versions=" + keys.keySet() + "]";
    }
}
