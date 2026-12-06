package ci.butiki.observability;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MaskingTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Code envoyé au 07 12 34 56 78                  | Code envoyé au ***78
            Code envoyé au +225 07 12 34 56 78             | Code envoyé au ***78
            Code envoyé au 0712345678.                     | Code envoyé au ***78.
            Client 77 123 45 67 créé                       | Client ***67 créé
            """)
    void masksPhoneNumbers(String text, String expected) {
        assertThat(Masking.mask(text)).isEqualTo(expected);
    }

    @Test
    void masksPhoneNumbersWithNonBreakingSpaces() {
        assertThat(Masking.mask("+225\u00a007\u00a012\u00a034\u00a056\u00a078")).isEqualTo("***78");
    }

    @Test
    void masksTokens() {
        // Jeton factice assemblé ici pour ne pas déclencher l'analyse de secrets.
        String jwt = String.join(
                ".",
                "eyJhbGciOiJIUzI1NiJ9",
                "eyJzdWIiOiIxMjM0NTY3ODkwIn0",
                "dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U");
        assertThat(Masking.mask("jeton " + jwt + " reçu")).isEqualTo("jeton [jeton] reçu");
        assertThat(Masking.mask("Authorization: Bearer abcdefgh12345678")).doesNotContain("abcdefgh12345678");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "password=s3cr3t!",
                "\"password\": \"s3cr3t!\"",
                "token=s3cr3t!",
                "refresh_token: s3cr3t!",
                "otp=s3cr3t!",
                "api-key=s3cr3t!"
            })
    void masksSecretFields(String text) {
        assertThat(Masking.mask(text)).doesNotContain("s3cr3t!").contains("***");
    }

    @Test
    void masksEmailAddresses() {
        assertThat(Masking.mask("Reçu envoyé à awa.kone@exemple.ci")).isEqualTo("Reçu envoyé à a***@exemple.ci");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Commande 1049 payée : 15 000 FCFA",
                "Identifiant 550e8400-e29b-41d4-a716-446655440000",
                "Démarré le 2026-12-06T19:00:00Z en 1234 ms",
                "Version 4.2.0"
            })
    void leavesOrdinaryTextAlone(String text) {
        assertThat(Masking.mask(text)).isEqualTo(text);
    }

    @Test
    void acceptsEmptyText() {
        assertThat(Masking.mask(null)).isNull();
        assertThat(Masking.mask("")).isEmpty();
    }
}
