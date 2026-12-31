package ci.butiki.identity;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.security.ProductionSettingsAutoConfiguration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Avec le profil prod et le vrai application.yaml : chaque variable oubliée ou d'exemple bloque le démarrage. */
class ProductionStartupTest {

    private static final Map<String, String> REAL = Map.ofEntries(
            Map.entry("SMS_PROVIDER", "none"),
            Map.entry("IDENTITY_SECRETS_KEY_1", "BwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwc="),
            Map.entry("INTERNAL_TOKEN", "internal-token-0123456789abcdefghijklmnop"),
            Map.entry("OTP_HMAC_KEY", "otp-hmac-key-0123456789abcdefghijklmnop"),
            Map.entry("IDENTITY_RECOVERY_HMAC_KEY", "identity-recovery-hmac-key-0123456789abcdefghijklmnop"),
            Map.entry("JWT_SIGNING_KEY", "jwt-signing-key-0123456789abcdefghijklmnop"), // gitleaks:allow
            Map.entry("DB_PASSWORD", "mot-de-passe-db_password"),
            Map.entry("VALKEY_PASSWORD", "mot-de-passe-valkey_password"),
            Map.entry("RABBITMQ_PASSWORD", "mot-de-passe-rabbitmq_password"));

    /** Message du refus de démarrer ; vide si le service démarre. */
    private static String failure(Map<String, String> changes) {
        Map<String, String> variables = new HashMap<>(REAL);
        variables.putAll(changes);
        return failureWithOnly(variables);
    }

    private static String failureWithOnly(Map<String, String> variables) {
        var message = new AtomicReference<>("");
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(ProductionSettingsAutoConfiguration.class))
                .withPropertyValues("spring.profiles.active=prod", "spring.config.location=classpath:/application.yaml")
                .withPropertyValues(variables.entrySet().stream()
                        .map(e -> e.getKey() + "=" + e.getValue())
                        .toArray(String[]::new))
                .run(context -> {
                    if (context.getStartupFailure() != null) {
                        message.set(context.getStartupFailure().getMessage());
                    }
                });
        return message.get();
    }

    @Test
    void startsWithRealKeys() {
        assertThat(failure(Map.of())).isEmpty();
    }

    @Test
    void refusesEveryMissingOrExampleValue() {
        // Sans la variable, c'est la valeur par défaut du application.yaml qui s'applique.
        REAL.keySet().stream().filter(name -> !name.endsWith("_PROVIDER")).forEach(name -> {
            Map<String, String> without = new HashMap<>(REAL);
            without.remove(name);
            assertThat(failureWithOnly(without)).as(name).contains(name + " : ");
            // Une version de clé peut être vide après rotation : le chiffrement exige alors la version active.
            if (!name.equals("IDENTITY_SECRETS_KEY_1")) {
                assertThat(failure(Map.of(name, ""))).as(name).contains(name + " : ");
            }
        });
    }

    @Test
    void refusesTheNullAesKey() {
        assertThat(failure(Map.of("IDENTITY_SECRETS_KEY_1", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")))
                .contains("IDENTITY_SECRETS_KEY_1 : clé nulle");
        assertThat(failure(Map.of("IDENTITY_SECRETS_KEY_2", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")))
                .contains("IDENTITY_SECRETS_KEY_2 : clé nulle");
    }

    @Test
    void refusesDevelopmentSettings() {
        assertThat(failure(Map.of("SMS_PROVIDER", "journal"))).contains("SMS_PROVIDER=journal");
        assertThat(failure(Map.of("MAIL_PROVIDER", "journal"))).contains("MAIL_PROVIDER=journal");
    }
}
