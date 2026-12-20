package ci.butiki.identity.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** Clés d'exemple : permises en développement, refusées sous le profil {@code prod}. */
class MfaConfigurationTest {

    private static final String ZERO_KEY = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";
    private static final String REAL_KEY =
            Base64.getEncoder().encodeToString(new byte[32]).replace('A', 'B');

    private final MfaConfiguration configuration = new MfaConfiguration();

    private static MockEnvironment environment(String... profiles) {
        var environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return environment;
    }

    private static MfaProperties mfa(String hmacKey) {
        return new MfaProperties(
                "Butiki",
                Duration.ofMinutes(10),
                Duration.ofMinutes(10),
                5,
                Duration.ofMinutes(15),
                Duration.ofHours(24),
                "0 0 4 * * *",
                hmacKey);
    }

    @Test
    void developmentAcceptsTheExampleKeys() {
        assertThatCode(() -> configuration.secretCipher(new SecretsProperties(1, Map.of(1, ZERO_KEY)), environment()))
                .doesNotThrowAnyException();
        assertThatCode(() -> configuration.recoveryCodes(mfa(MfaConfiguration.DEV_HMAC_KEY), environment()))
                .doesNotThrowAnyException();
    }

    @Test
    void productionRefusesTheExampleSecretsKey() {
        assertThatThrownBy(() ->
                        configuration.secretCipher(new SecretsProperties(1, Map.of(1, ZERO_KEY)), environment("prod")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("interdite en production");
    }

    @Test
    void productionRefusesAMissingSecretsKey() {
        assertThatThrownBy(
                        () -> configuration.secretCipher(new SecretsProperties(1, Map.of(1, "")), environment("prod")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IDENTITY_SECRETS_KEY_1");
    }

    @Test
    void productionAcceptsARealKey() {
        var cipher = configuration.secretCipher(new SecretsProperties(1, Map.of(1, REAL_KEY)), environment("prod"));

        assertThat(cipher.activeVersion()).isEqualTo(1);
    }

    @Test
    void productionRefusesTheExampleRecoveryKey() {
        assertThatThrownBy(() -> configuration.recoveryCodes(mfa(MfaConfiguration.DEV_HMAC_KEY), environment("prod")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IDENTITY_RECOVERY_HMAC_KEY");
        assertThatThrownBy(() -> configuration.recoveryCodes(mfa(""), environment("prod")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void lockDurationsDoubleUpToTheCeiling() {
        MfaProperties properties = mfa("x".repeat(20));

        assertThat(properties.lockDuration(1)).isEqualTo(Duration.ofMinutes(15));
        assertThat(properties.lockDuration(2)).isEqualTo(Duration.ofMinutes(30));
        assertThat(properties.lockDuration(3)).isEqualTo(Duration.ofHours(1));
        assertThat(properties.lockDuration(20)).isEqualTo(Duration.ofHours(24));
    }
}
