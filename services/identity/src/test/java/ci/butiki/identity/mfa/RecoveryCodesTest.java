package ci.butiki.identity.mfa;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecoveryCodesTest {

    private final RecoveryCodes codes = new RecoveryCodes("une-cle-de-test-assez-longue");

    @Test
    void generatesTenDistinctCodesInTheExpectedFormat() {
        List<String> batch = codes.generate();

        assertThat(batch).hasSize(10).doesNotHaveDuplicates();
        assertThat(batch).allSatisfy(code -> assertThat(code).matches("[A-HJ-NP-Z2-7]{5}-[A-HJ-NP-Z2-7]{5}"));
    }

    @Test
    void normalizationIgnoresCaseDashesAndSpaces() {
        assertThat(RecoveryCodes.normalize("abcde-fgh23")).isEqualTo("ABCDEFGH23");
        assertThat(RecoveryCodes.normalize(" ABCDE FGH23 ")).isEqualTo("ABCDEFGH23");
        assertThat(RecoveryCodes.normalize("ABCDEFGH23")).isEqualTo("ABCDEFGH23");
    }

    @Test
    void normalizationRejectsWhatCannotBeACode() {
        assertThat(RecoveryCodes.normalize(null)).isEmpty();
        assertThat(RecoveryCodes.normalize("ABCDE")).isEmpty();
        assertThat(RecoveryCodes.normalize("ABCDE-FGHI2")).isEmpty(); // I n'existe pas dans l'alphabet
        assertThat(RecoveryCodes.normalize("ABCDE-FGH2O")).isEmpty(); // ni O
        assertThat(RecoveryCodes.normalize("ABCDE-FGH201")).isEmpty();
    }

    @Test
    void hashIsStableKeyedAndPerAccount() {
        UUID account = UUID.randomUUID();
        byte[] hash = codes.hash(account, "ABCDEFGH23");

        assertThat(hash).hasSize(32).isEqualTo(codes.hash(account, "ABCDEFGH23"));
        assertThat(hash).isNotEqualTo(codes.hash(UUID.randomUUID(), "ABCDEFGH23"));
        assertThat(hash).isNotEqualTo(new RecoveryCodes("une-autre-cle-assez-longue").hash(account, "ABCDEFGH23"));
        assertThat(codes.ipHash("198.51.100.7")).hasSize(32);
    }
}
