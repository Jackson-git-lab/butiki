package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Mêmes cas que la validation du téléphone dans la vitrine (apps/vitrine, lib/checkout.test.ts). */
class CustomerPhonesTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            07 12 34 56 78        | +2250712345678
            07.12.34.56.78        | +2250712345678
            07-12-34-56-78        | +2250712345678
            0712345678            | +2250712345678
            0512345678            | +2250512345678
            0112345678            | +2250112345678
            +225 07 12 34 56 78   | +2250712345678
            +2250712345678        | +2250712345678
            00225 07 12 34 56 78  | +2250712345678
            0022507 12 34 56 78   | +2250712345678
            +33 6 12 34 56 78     | +33612345678
            0033612345678         | +33612345678
            """)
    void acceptsCommonWaysToWriteAMobileNumber(String input, String expected) {
        assertThat(CustomerPhones.normalize(input)).contains(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "   ",
                "abc",
                "071234567",
                "07123456789",
                "0612345678",
                "0812345678",
                "0212345678",
                "2721234567",
                "+225 27 21 23 45 67",
                "+225 21 21 23 45 67",
                "+2250612345678",
                "+22507123456",
                "+0123456789",
                "+33123",
            })
    void refusesLandlinesUnknownPrefixesAndMalformedNumbers(String input) {
        assertThat(CustomerPhones.normalize(input)).isEqualTo(Optional.empty());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            CI | +225 07 12 34 56 78 | +2250712345678 | +225 21 23 45 67 89 | +22507123
            SN | +221 70 123 45 67 | +221701234567 | +221 30 101 23 45 | +2217012
            ML | +223 65 01 23 45 | +22365012345 | +223 20 21 23 45 | +2236501
            BF | 0022670123456 | +22670123456 | +226 20 49 12 34 | +2267012
            NE | +227 93 12 34 56 | +22793123456 | +227 20 20 12 34 | +2279312
            CM | +237 6 71 23 45 67 | +237671234567 | +237 222 12 34 56 | +2376712
            GN | +224 601 12 34 56 | +224601123456 | +224 30 24 12 34 | +2246011
            GM | +220 30 12 345 | +2203012345 | +220 566 12 34 | +220301
            SL | +232 25 123456 | +23225123456 | +232 22 22 21 23 | +2322512
            UG | +256 712 345678 | +256712345678 | +256 31 2345678 | +2567123
            """)
    void acceptsAMobileOfEachCoveredCountry(
            String country, String input, String expected, String landline, String tooShort) {
        assertThat(CustomerPhones.normalize(input).orElseThrow()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            CI | +225 07 12 34 56 78 | +2250712345678 | +225 21 23 45 67 89 | +22507123
            SN | +221 70 123 45 67 | +221701234567 | +221 30 101 23 45 | +2217012
            ML | +223 65 01 23 45 | +22365012345 | +223 20 21 23 45 | +2236501
            BF | 0022670123456 | +22670123456 | +226 20 49 12 34 | +2267012
            NE | +227 93 12 34 56 | +22793123456 | +227 20 20 12 34 | +2279312
            CM | +237 6 71 23 45 67 | +237671234567 | +237 222 12 34 56 | +2376712
            GN | +224 601 12 34 56 | +224601123456 | +224 30 24 12 34 | +2246011
            GM | +220 30 12 345 | +2203012345 | +220 566 12 34 | +220301
            SL | +232 25 123456 | +23225123456 | +232 22 22 21 23 | +2322512
            UG | +256 712 345678 | +256712345678 | +256 31 2345678 | +2567123
            """)
    void refusesLandlinesAndTooShortNumbersOfEachCoveredCountry(
            String country, String input, String expected, String landline, String tooShort) {
        assertThat(CustomerPhones.normalize(landline)).isEmpty();
        assertThat(CustomerPhones.normalize(tooShort)).isEmpty();
    }
}
