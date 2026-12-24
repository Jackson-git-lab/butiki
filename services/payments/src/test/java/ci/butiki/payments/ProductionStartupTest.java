package ci.butiki.payments;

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

    private static final String KEY = "BwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwc=";

    private static final Map<String, String> REAL = Map.ofEntries(
            Map.entry("INTERNAL_TOKEN", "internal-token-0123456789abcdefghijklmnop"),
            Map.entry("PAYMENT_LINK_KEY", "payment-link-key-0123456789abcdefghijklmnop"),
            Map.entry("PAYMENTS_HASH_KEY", "payments-hash-key-0123456789abcdefghijklmnop"),
            Map.entry("PAYMENTS_SECRETS_KEY", KEY),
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
        REAL.keySet().forEach(name -> {
            Map<String, String> without = new HashMap<>(REAL);
            without.remove(name);
            assertThat(failureWithOnly(without)).as(name).contains(name + " : ");
            assertThat(failure(Map.of(name, ""))).as(name).contains(name + " : ");
        });
    }

    @Test
    void refusesTheNullAesKey() {
        assertThat(failure(Map.of("PAYMENTS_SECRETS_KEY", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")))
                .contains("PAYMENTS_SECRETS_KEY : clé nulle");
    }

    @Test
    void refusesDevelopmentSettings() {
        assertThat(failure(Map.of("JEKO_SIMULATOR", "true"))).contains("JEKO_SIMULATOR=true");
    }

    @Test
    void refusesExampleProviderSecrets() {
        assertThat(failure(Map.of("JEKO_API_KEY", "dev-seulement-a-remplacer")))
                .contains("JEKO_API_KEY : valeur d'exemple");
        assertThat(failure(Map.of("JEKO_PLATFORM_CI_WEBHOOK_SECRET", "whsec_sim_butiki_ci")))
                .contains("JEKO_PLATFORM_CI_WEBHOOK_SECRET : valeur d'exemple");
    }
}
