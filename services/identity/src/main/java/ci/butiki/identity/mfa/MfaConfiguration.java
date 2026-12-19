package ci.butiki.identity.mfa;

import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Clés de la validation en deux étapes. En développement, des valeurs d'exemple suffisent ; avec le profil
 * {@code prod}, le service refuse de démarrer si une clé manque ou garde la valeur d'exemple.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({MfaProperties.class, SecretsProperties.class})
class MfaConfiguration {

    static final String DEV_HMAC_KEY = "dev-seulement-a-remplacer";
    private static final int MIN_HMAC_KEY_LENGTH = 16;

    @Bean
    SecretCipher secretCipher(SecretsProperties properties, Environment environment) {
        boolean production = environment.acceptsProfiles(Profiles.of("prod"));
        Map<Integer, byte[]> keys = new HashMap<>();
        properties.keys().forEach((version, encoded) -> {
            if (encoded != null && !encoded.isBlank()) {
                byte[] key = decode(version, encoded.strip());
                // La clé nulle de développement ne doit jamais protéger de vrais secrets.
                if (production && Arrays.equals(key, new byte[key.length])) {
                    throw new IllegalStateException("Clé maître version " + version
                            + " : la clé d'exemple est interdite en production (IDENTITY_SECRETS_KEY_" + version + ")");
                }
                keys.put(version, key);
            }
        });
        return new SecretCipher(keys, properties.activeVersion());
    }

    @Bean
    RecoveryCodes recoveryCodes(MfaProperties properties, Environment environment) {
        String key = properties.recoveryHmacKey() == null
                ? ""
                : properties.recoveryHmacKey().strip();
        boolean production = environment.acceptsProfiles(Profiles.of("prod"));
        if (key.length() < MIN_HMAC_KEY_LENGTH || (production && key.equals(DEV_HMAC_KEY))) {
            throw new IllegalStateException(
                    "butiki.mfa.recovery-hmac-key manquante ou d'exemple (IDENTITY_RECOVERY_HMAC_KEY)");
        }
        return new RecoveryCodes(key);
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
