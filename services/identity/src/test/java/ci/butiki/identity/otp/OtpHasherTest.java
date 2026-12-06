package ci.butiki.identity.otp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.Duration;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class OtpHasherTest {

    private final OtpHasher hasher = new OtpHasher(properties("une-cle-de-test-assez-longue"));

    static OtpProperties properties(String key) {
        return new OtpProperties(
                Duration.ofMinutes(5),
                5,
                Duration.ofMinutes(15),
                Duration.ofSeconds(60),
                Duration.ofHours(1),
                5,
                20,
                60,
                key);
    }

    @Test
    void codesHaveSixDigitsAndVary() {
        var codes = new HashSet<String>();
        for (int i = 0; i < 200; i++) {
            String code = hasher.newCode();
            assertThat(code).matches("\\d{6}");
            codes.add(code);
        }
        assertThat(codes).hasSizeGreaterThan(190);
    }

    @Test
    void hashDependsOnPhoneAndKey() {
        String hash = hasher.codeHash("+2250712345678", "123456");

        assertThat(hash).doesNotContain("123456").hasSize(64);
        assertThat(OtpHasher.matches(hash, hasher.codeHash("+2250712345678", "123456")))
                .isTrue();
        assertThat(OtpHasher.matches(hash, hasher.codeHash("+2250501020304", "123456")))
                .as("même code, autre numéro")
                .isFalse();
        assertThat(OtpHasher.matches(
                        hash,
                        new OtpHasher(properties("une-autre-cle-secrete-xyz")).codeHash("+2250712345678", "123456")))
                .as("autre clé")
                .isFalse();
        assertThat(OtpHasher.matches(null, hash)).isFalse();
    }

    @Test
    void phoneKeyHidesTheNumber() {
        assertThat(hasher.phoneKey("+2250712345678")).hasSize(32).doesNotContain("0712345678");
    }

    @Test
    void refusesShortKey() {
        assertThatIllegalStateException().isThrownBy(() -> new OtpHasher(properties("court")));
    }
}
