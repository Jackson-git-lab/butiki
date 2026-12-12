package ci.butiki.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RecipientHasherTest {

    @Test
    void hashIsStableAndDependsOnTheKey() {
        var hasher = new RecipientHasher("cle-un");

        assertThat(hasher.hash("+2250712345678")).hasSize(32).isEqualTo(hasher.hash("+2250712345678"));
        assertThat(hasher.hash("+2250712345678")).isNotEqualTo(hasher.hash("+2250712345679"));
        assertThat(new RecipientHasher("cle-deux").hash("+2250712345678")).isNotEqualTo(hasher.hash("+2250712345678"));
    }

    @Test
    void hintKeepsOnlyTheLastDigits() {
        var hasher = new RecipientHasher("cle");

        assertThat(hasher.hint("+2250712345678")).isEqualTo("***78");
        assertThat(hasher.hint("client@example.com")).isEqualTo("c***@example.com");
    }
}
