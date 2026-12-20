package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ImportPricesTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            15000        | 15000
            15 000       | 15000
            15 000       | 15000
            1.500        | 1500
            1,500        | 1500
            1.500.000    | 1500000
            1 500,00     | 1500
            15000.00     | 15000
            15000 FCFA   | 15000
            15000F       | 15000
            """)
    void readsWholeAmountsInTheShopCurrency(String text, long expected) throws Exception {
        assertThat(ImportPrices.parse(text, 0)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            12,5        | 1250
            12.50       | 1250
            12          | 1200
            1.234,56    | 123456
            1,234.56    | 123456
            1.500       | 150000
            0,05        | 5
            """)
    void readsDecimalsAccordingToTheCurrencyMinorUnit(String text, long expected) throws Exception {
        assertThat(ImportPrices.parse(text, 2)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            abc             | INVALID_NUMBER
            12abc           | INVALID_NUMBER
            1e3             | INVALID_NUMBER
            1.2.3,4         | INVALID_NUMBER
            -500            | NEGATIVE
            0               | NEGATIVE
            1500,5          | TOO_MANY_DECIMALS
            0,5             | TOO_MANY_DECIMALS
            99999999999999  | TOO_LARGE
            """)
    void refusesWhatIsNotAValidPrice(String text, ImportPrices.Problem problem) {
        assertThatThrownBy(() -> ImportPrices.parse(text, 0))
                .isInstanceOfSatisfying(
                        ImportPrices.PriceException.class,
                        e -> assertThat(e.problem()).isEqualTo(problem));
    }

    @Test
    void refusesMoreDecimalsThanTheCurrencyHas() {
        assertThatThrownBy(() -> ImportPrices.parse("12,3456", 2))
                .isInstanceOfSatisfying(
                        ImportPrices.PriceException.class,
                        e -> assertThat(e.problem()).isEqualTo(ImportPrices.Problem.TOO_MANY_DECIMALS));
    }
}
