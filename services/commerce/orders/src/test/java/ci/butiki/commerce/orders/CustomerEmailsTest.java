package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CustomerEmailsTest {

    @ParameterizedTest
    @ValueSource(strings = {"awa@example.com", "  Awa@Example.COM ", "a.b+c@mail.example.sn"})
    void aValidAddressIsLowercasedAndTrimmed(String raw) {
        assertThat(CustomerEmails.normalize(raw)).hasValue(raw.strip().toLowerCase());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "awa", "awa@", "@example.com", "awa@example", "a wa@example.com", "a@@b.com"})
    void anInvalidAddressIsRefused(String raw) {
        assertThat(CustomerEmails.normalize(raw)).isEqualTo(Optional.empty());
    }

    @org.junit.jupiter.api.Test
    void aTooLongAddressIsRefused() {
        assertThat(CustomerEmails.normalize("a".repeat(250) + "@b.cd")).isEmpty();
    }
}
