package ci.butiki.identity.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PhoneNumbersTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "0712345678",
                "07 12 34 56 78",
                "07.12.34.56.78",
                "+225 07 12 34 56 78",
                "002250712345678",
                " +2250712345678 ",
                "07 12 34 56 78"
            })
    void normalizesIvorianNumbers(String raw) {
        assertThat(PhoneNumbers.normalize(raw)).isEqualTo("+2250712345678");
    }

    @ParameterizedTest
    @ValueSource(strings = {"+33 6 12 34 56 78", "0033612345678"})
    void keepsInternationalNumbers(String raw) {
        assertThat(PhoneNumbers.normalize(raw)).isEqualTo("+33612345678");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"12345", "071234567", "abc", "+0712345678", "+22507123456789999"})
    void rejectsInvalidNumbers(String raw) {
        assertThatIllegalArgumentException().isThrownBy(() -> PhoneNumbers.normalize(raw));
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
        assertThat(PhoneNumbers.normalize(input)).isEqualTo(expected);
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
        assertThatIllegalArgumentException().isThrownBy(() -> PhoneNumbers.normalize(landline));
        assertThatIllegalArgumentException().isThrownBy(() -> PhoneNumbers.normalize(tooShort));
    }
}
