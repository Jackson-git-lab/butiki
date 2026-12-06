package ci.butiki.identity.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class EmailsTest {

    @Test
    void trimsAndLowercases() {
        assertThat(Emails.normalize("  Awa.Kone@Exemple.CI ")).isEqualTo("awa.kone@exemple.ci");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"awa", "awa@", "@exemple.ci", "awa@exemple", "a wa@exemple.ci", "a@b@c.ci"})
    void rejectsInvalidAddresses(String raw) {
        assertThatIllegalArgumentException().isThrownBy(() -> Emails.normalize(raw));
    }
}
