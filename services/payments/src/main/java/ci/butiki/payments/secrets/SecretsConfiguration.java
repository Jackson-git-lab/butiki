package ci.butiki.payments.secrets;

import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SecretsProperties.class)
class SecretsConfiguration {

    /** Sans clé maître valide, le service ne démarre pas. */
    @Bean
    SecretCipher secretCipher(
            SecretsProperties properties, @Value("${butiki.payments.jeko.simulator:false}") boolean simulator) {
        Map<Integer, byte[]> keys = new HashMap<>();
        properties.keys().forEach((version, encoded) -> {
            if (!encoded.isBlank()) {
                byte[] key = decode(version, encoded.strip());
                // La clé nulle de .env.example ne doit jamais protéger de vrais secrets.
                if (!simulator && Arrays.equals(key, new byte[key.length])) {
                    throw new IllegalStateException("Clé maître version " + version
                            + " : la clé d'exemple n'est permise qu'avec le simulateur");
                }
                keys.put(version, key);
            }
        });
        return new SecretCipher(keys, properties.activeVersion());
    }

    @Bean
    NumberFingerprint numberFingerprint(
            SecretsProperties properties, @Value("${butiki.payments.jeko.simulator:false}") boolean simulator) {
        String key = properties.hashKey().strip();
        if (key.isEmpty() || (!simulator && key.equals("dev-seulement-a-remplacer"))) {
            throw new IllegalStateException("butiki.payments.secrets.hash-key manquante (PAYMENTS_HASH_KEY)");
        }
        return new NumberFingerprint(key);
    }

    private static byte[] decode(int version, String encoded) {
        try {
            return Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            // Sans la cause : son message pourrait citer un morceau de la clé.
            throw new IllegalStateException("Clé maître version " + version + " : base64 invalide");
        }
    }
}
