package ci.butiki.identity.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;

class SigningKeysTest {

    // Clés générées à chaque test : aucune clé privée n'est écrite dans le dépôt.
    private static final KeyPair CURRENT = rsa(2048);
    private static final KeyPair RETIRED = rsa(2048);

    @Test
    void loadsPemKeyAndNamesItByThumbprint() throws Exception {
        var keys = new SigningKeys(
                properties(pem("PRIVATE KEY", CURRENT.getPrivate().getEncoded()), List.of()));

        assertThat(keys.signing().isPrivate()).isTrue();
        assertThat(keys.signing().getKeyID())
                .isEqualTo(keys.signing().computeThumbprint().toString());
        assertThat(keys.signing().toRSAPublicKey()).isEqualTo(CURRENT.getPublic());
    }

    @Test
    void publishesOnlyPublicKeysIncludingRetiredOnes() throws Exception {
        var keys = new SigningKeys(properties(
                pem("PRIVATE KEY", CURRENT.getPrivate().getEncoded()),
                List.of(pem("PUBLIC KEY", RETIRED.getPublic().getEncoded()))));

        assertThat(keys.publicKeys().getKeys()).hasSize(2).noneMatch(k -> k.isPrivate());
        assertThat(keys.publicKeys().getKeys().getFirst().getKeyID())
                .isEqualTo(keys.signing().getKeyID());
        assertThat(keys.publicKeys().toString()).doesNotContain("\"d\"");
    }

    @Test
    void generatesEphemeralKeyWhenNoneConfigured() {
        var first = new SigningKeys(properties("", List.of()));
        var second = new SigningKeys(properties(null, List.of()));

        assertThat(first.signing().size()).isEqualTo(2048);
        assertThat(first.signing().getKeyID()).isNotEqualTo(second.signing().getKeyID());
    }

    @Test
    void rejectsWeakOrUnreadableKeys() {
        var weak = pem("PRIVATE KEY", rsa(1024).getPrivate().getEncoded());
        assertThatThrownBy(() -> new SigningKeys(properties(weak, List.of()))).hasMessageContaining("2048");
        assertThatThrownBy(() -> new SigningKeys(properties("pas une clé", List.of())))
                .hasMessageContaining("butiki.jwt.signing-key");
        assertThatThrownBy(() -> new SigningKeys(
                        properties("", List.of("-----BEGIN PUBLIC KEY-----\n@@\n-----END PUBLIC KEY-----"))))
                .hasMessageContaining("retired-public-keys");
    }

    private static JwtProperties properties(String signingKey, List<String> retired) {
        return new JwtProperties(
                "https://api.butiki.test", "butiki", Duration.ofMinutes(15), null, signingKey, retired);
    }

    private static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der)
                + "\n-----END " + type + "-----\n";
    }

    private static KeyPair rsa(int bits) {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(bits);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
