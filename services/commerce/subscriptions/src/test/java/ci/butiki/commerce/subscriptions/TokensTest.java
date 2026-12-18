package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TokensTest {

    private static final Instant START = Instant.parse("2027-01-18T08:00:00Z");

    private final RenewalLinks links = new RenewalLinks("cle-de-test");
    private final UUID shop = UUID.randomUUID();

    @Test
    void aRenewalLinkGivesBackTheShopAndThePeriodItWasIssuedFor() {
        String token = links.issue(shop, START);

        assertThat(token).hasSize(55);
        assertThat(links.verify(token)).hasValueSatisfying(link -> {
            assertThat(link.shopId()).isEqualTo(shop);
            assertThat(link.periodStart()).isEqualTo(START);
        });
    }

    @Test
    void aRenewalLinkIsRefusedWhenModifiedTruncatedOrSignedWithAnotherKey() {
        String token = links.issue(shop, START);
        String otherPeriod = links.issue(shop, START.plusSeconds(1));
        String forged = otherPeriod.substring(0, 33) + token.substring(33);

        assertThat(links.verify(forged)).isEmpty();
        assertThat(links.verify(token.substring(1))).isEmpty();
        assertThat(links.verify(token.replace('.', '-'))).isEmpty();
        assertThat(links.verify("")).isEmpty();
        assertThat(links.verify(null)).isEmpty();
        assertThat(new RenewalLinks("autre-cle").verify(token)).isEmpty();
        assertThat(links.verify("é".repeat(55))).isEmpty();
    }

    @Test
    void thePaymentTokenHasTheFormatPaymentsChecks() {
        UUID charge = UUID.fromString("0193a2b4-7c19-7000-8000-00000000abcd");
        PaymentTokens tokens = new PaymentTokens("cle-de-test");

        String token = tokens.issue(charge);

        assertThat(token).hasSize(45).contains(".");
        assertThat(token).isEqualTo(tokens.issue(charge));
        assertThat(token).isNotEqualTo(new PaymentTokens("autre-cle").issue(charge));
    }
}
