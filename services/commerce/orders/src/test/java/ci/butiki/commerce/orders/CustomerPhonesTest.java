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
}
