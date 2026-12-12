package ci.butiki.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AmountsTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            17000   | XOF | fr | 17 000 FCFA
            500     | XAF | fr | 500 FCFA
            1250000 | GNF | fr | 1 250 000 GNF
            150000  | GMD | en | 1,500 GMD
            150050  | SLE | en | 1,500.50 SLE
            150050  | GMD | fr | 1 500,50 GMD
            50000   | UGX | en | 50,000 UGX
            """)
    void usesTheCurrencyOfTheShop(long amount, String currency, String language, String expected) {
        assertThat(Amounts.format(amount, currency, language)).isEqualTo(expected);
    }
}
