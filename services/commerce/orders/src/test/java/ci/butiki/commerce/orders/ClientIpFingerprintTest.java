package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ClientIpFingerprintTest {

    private final ClientIpFingerprint fingerprint = new ClientIpFingerprint("cle-de-test-0123456789");
    private final OrdersConfiguration configuration = new OrdersConfiguration();

    @Test
    void theSameAddressGivesTheSameHexFingerprintAndNeverTheAddress() {
        String first = fingerprint.of("203.0.113.7");

        assertThat(first).matches("[0-9a-f]{64}").doesNotContain("203.0.113.7");
        assertThat(fingerprint.of(" 203.0.113.7 ")).isEqualTo(first);
    }

    @Test
    void twoAddressesGiveTwoFingerprints() {
        assertThat(fingerprint.of("203.0.113.7")).isNotEqualTo(fingerprint.of("203.0.113.8"));
    }

    @Test
    void anotherKeyGivesAnotherFingerprint() {
        assertThat(new ClientIpFingerprint("autre-cle-0123456789").of("203.0.113.7"))
                .isNotEqualTo(fingerprint.of("203.0.113.7"));
    }

    @Test
    void withoutAddressThereIsNoFingerprint() {
        assertThat(fingerprint.of(null)).isNull();
        assertThat(fingerprint.of("  ")).isNull();
    }

    @Test
    void developmentAcceptsTheExampleKey() {
        var dev = new MockEnvironment();

        assertThat(configuration.clientIpFingerprint(new RiskProperties(OrdersConfiguration.DEV_KEY), dev))
                .isNotNull();
    }

    @Test
    void productionRefusesAMissingShortOrExampleKey() {
        var prod = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prod.setActiveProfiles("prod");

        for (String key : new String[] {null, "", "trop-courte", OrdersConfiguration.DEV_KEY}) {
            assertThatThrownBy(() -> configuration.clientIpFingerprint(new RiskProperties(key), prod))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("RISK_IP_KEY");
        }
        assertThat(configuration.clientIpFingerprint(new RiskProperties("une-vraie-cle-aleatoire-32-car"), prod))
                .isNotNull();
    }
}
