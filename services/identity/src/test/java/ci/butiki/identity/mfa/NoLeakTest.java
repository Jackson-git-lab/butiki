package ci.butiki.identity.mfa;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.mfa.SecretCipher.Sealed;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Ni un secret, ni un code, ni une clé ne doit sortir d'un {@code toString} : les journaux les affichent. */
class NoLeakTest {

    @Test
    void secretsAndCodesStayOutOfToString() {
        String secret = "JBSWY3DPEHPK3PXP";
        String code = "ABCDE-FGH23";

        assertThat(new MfaService.Setup(secret, "otpauth://totp/x?secret=" + secret, 600).toString())
                .doesNotContain(secret);
        assertThat(new MfaService.RecoveryCodeBatch(List.of(code)).toString()).doesNotContain(code);
        assertThat(new Sealed(new byte[] {42, 43}, 1).toString()).doesNotContain("42");
        assertThat(new SecretsProperties(1, Map.of(1, "cle-en-base64-secrete")).toString())
                .doesNotContain("cle-en-base64-secrete");
        assertThat(new MfaProperties(
                                "Butiki",
                                Duration.ofMinutes(10),
                                Duration.ofMinutes(10),
                                5,
                                Duration.ofMinutes(15),
                                Duration.ofHours(24),
                                "0 0 4 * * *",
                                "cle-hmac-secrete")
                        .toString())
                .doesNotContain("cle-hmac-secrete");
        assertThat(new MfaStore.Credentials(UUID.randomUUID(), new Sealed(new byte[48], 1), null, true).toString())
                .doesNotContain("secret");
    }
}
