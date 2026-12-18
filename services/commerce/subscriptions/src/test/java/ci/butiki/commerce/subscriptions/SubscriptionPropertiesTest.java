package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.commerce.subscriptions.SubscriptionProperties.Terms;
import ci.butiki.commerce.tenancy.Country;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SubscriptionPropertiesTest {

    private static final Terms CI = new Terms("XOF", 150, 150, 100, 2_000_000);

    @Test
    void essentielCostsFiveThousandAndTheFeesAreOneHundredFiftyThree() {
        var charge = CI.charge(5_000).orElseThrow();

        assertThat(charge.feeAmount()).isEqualTo(153);
        assertThat(charge.payableAmount()).isEqualTo(5_153);
    }

    @Test
    void anAmountOutsideTheLimitsCannotBePaidOnline() {
        assertThat(CI.charge(10)).isEmpty();
        assertThat(CI.charge(5_000_000)).isEmpty();
    }

    @Test
    void aCurrencyThatDoesNotMatchTheCountryBlocksTheStartup() {
        assertThatThrownBy(() -> new SubscriptionProperties(
                        14, 7, 5, "k", "k", Map.of(Country.CI, new Terms("EUR", 150, 150, 100, 1000))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aCountryWithoutTermsHasNoPaymentAndItsWholeGraceCountsAsAnOutage() {
        var properties = new SubscriptionProperties(14, 7, 5, "k", "k", Map.of(Country.CI, CI));
        var outages = new ConfiguredPaymentOutages(properties);
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = from.plus(Duration.ofDays(7));

        assertThat(properties.termsFor(Country.SN)).isEmpty();
        assertThat(outages.downtime(Country.CI, from, to)).isZero();
        assertThat(outages.downtime(Country.SN, from, to)).isEqualTo(Duration.ofDays(7));
    }
}
