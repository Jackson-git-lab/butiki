package ci.butiki.commerce.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PaymentFeesTest {

    /** Côte d'Ivoire : 2,5 % à l'encaissement, 1,5 % au reversement. */
    @ParameterizedTest
    @CsvSource({
        "0, 0",
        "1, 3",
        "100, 105",
        "10000, 10411",
        "11500, 11973",
        "2000000, 2082052",
    })
    void grossInCoteDIvoire(long price, long gross) {
        assertThat(PaymentFees.gross(price, 250, 150)).isEqualTo(gross);
    }

    @Test
    void withoutRatesTheCustomerPaysThePrice() {
        assertThat(PaymentFees.gross(10_000, 0, 0)).isEqualTo(10_000);
    }

    @Test
    void theMerchantAlwaysReceivesThePriceAndTheCustomerNeverPaysMoreThanNeeded() {
        var random = new Random(42);
        for (int i = 0; i < 100_000; i++) {
            long price = i < 5_000 ? i : random.nextLong(100_000_000);
            int collection = random.nextInt(1_000);
            int payout = random.nextInt(1_000);

            long gross = PaymentFees.gross(price, collection, payout);

            long needed = price + roundedUp(price, payout);
            assertThat(gross - roundedUp(gross, collection)).isGreaterThanOrEqualTo(needed);
            if (gross > 0) {
                assertThat(gross - 1 - roundedUp(gross - 1, collection)).isLessThan(needed);
            }
        }
    }

    @Test
    void anAmountTooLargeToBeComputedIsRefused() {
        assertThatThrownBy(() -> PaymentFees.gross(Long.MAX_VALUE / 100, 250, 150))
                .isInstanceOf(ArithmeticException.class);
    }

    /** Frais d'un taux, arrondis au-dessus comme le prestataire peut le faire. */
    private static long roundedUp(long amount, int rateBps) {
        return (amount * rateBps + 9_999) / 10_000;
    }
}
