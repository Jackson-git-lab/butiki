package ci.butiki.payments.secrets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SecretCipherTest {

    private static final String SECRET = "valeur-a-proteger";

    private final UUID shop = UUID.randomUUID();
    private final SecretCipher cipher = new SecretCipher(Map.of(1, key(1)), 1);

    private static byte[] key(int fill) {
        byte[] key = new byte[32];
        Arrays.fill(key, (byte) fill);
        return key;
    }

    @Test
    void decryptsWhatItEncryptedWithANewNonceEachTime() {
        EncryptedSecret first = cipher.encrypt(SECRET, shop, "api_key_enc");
        EncryptedSecret second = cipher.encrypt(SECRET, shop, "api_key_enc");

        assertThat(cipher.decrypt(first, shop, "api_key_enc")).isEqualTo(SECRET);
        assertThat(first.data()).isNotEqualTo(second.data());
        assertThat(new String(first.data())).doesNotContain(SECRET);
        assertThat(first.keyVersion()).isEqualTo(1);
    }

    @Test
    void aValueMovedOrAlteredCannotBeRead() {
        EncryptedSecret secret = cipher.encrypt(SECRET, shop, "api_key_enc");
        byte[] altered = secret.data().clone();
        altered[altered.length - 1] ^= 1;

        assertThatThrownBy(() -> cipher.decrypt(secret, UUID.randomUUID(), "api_key_enc"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt(secret, shop, "api_key_id_enc"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt(new EncryptedSecret(altered, 1), shop, "api_key_enc"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt(new EncryptedSecret(new byte[5], 1), shop, "api_key_enc"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt(new EncryptedSecret(secret.data(), 9), shop, "api_key_enc"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void afterARotationOldValuesStayReadableAndNewOnesUseTheNewKey() {
        EncryptedSecret old = cipher.encrypt(SECRET, shop, "api_key_enc");
        var rotated = new SecretCipher(Map.of(1, key(1), 2, key(2)), 2);

        assertThat(rotated.decrypt(old, shop, "api_key_enc")).isEqualTo(SECRET);
        assertThat(rotated.encrypt(SECRET, shop, "api_key_enc").keyVersion()).isEqualTo(2);
    }

    @Test
    void refusesToStartWithoutAValidMasterKey() {
        var configuration = new SecretsConfiguration();
        String zero = Base64.getEncoder().encodeToString(new byte[32]);

        assertThatThrownBy(() -> configuration.secretCipher(new SecretsProperties(1, Map.of(1, ""), ""), false))
                .hasMessageContaining("PAYMENTS_SECRETS_KEY");
        assertThatThrownBy(() -> configuration.secretCipher(new SecretsProperties(1, Map.of(1, "AQEB"), ""), false))
                .hasMessageContaining("32 octets");
        assertThatThrownBy(() -> configuration.secretCipher(new SecretsProperties(1, Map.of(1, "%%%"), ""), false))
                .hasMessageContaining("base64");
        assertThatThrownBy(() -> configuration.secretCipher(new SecretsProperties(1, Map.of(1, zero), ""), false))
                .hasMessageContaining("simulateur");
        assertThat(configuration.secretCipher(new SecretsProperties(1, Map.of(1, zero), ""), true))
                .isNotNull();
        assertThat(new SecretsProperties(1, Map.of(1, zero), "").toString()).doesNotContain(zero);
    }

    @Test
    void theFingerprintKeyIsRequiredAndTheExampleOneOnlyWorksWithTheSimulator() {
        var configuration = new SecretsConfiguration();
        String example = "dev-seulement-a-remplacer";

        assertThatThrownBy(() -> configuration.numberFingerprint(new SecretsProperties(1, Map.of(), ""), true))
                .hasMessageContaining("PAYMENTS_HASH_KEY");
        assertThatThrownBy(() -> configuration.numberFingerprint(new SecretsProperties(1, Map.of(), example), false))
                .hasMessageContaining("PAYMENTS_HASH_KEY");
        var fingerprint = configuration.numberFingerprint(new SecretsProperties(1, Map.of(), example), true);
        assertThat(fingerprint.of("+2250700000000"))
                .hasSize(64)
                .isEqualTo(fingerprint.of("+2250700000000"))
                .isNotEqualTo(fingerprint.of("+2250700000001"));
    }
}
