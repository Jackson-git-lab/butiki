package ci.butiki.identity.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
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
}
