package ci.butiki.identity.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.identity.mfa.SecretCipher.Sealed;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SecretCipherTest {

    private static final byte[] KEY_1 = filled(1);
    private static final byte[] KEY_2 = filled(2);

    private final SecretCipher cipher = new SecretCipher(Map.of(1, KEY_1), 1);
    private final byte[] secret = filled(7, 20);
    private final UUID account = UUID.randomUUID();

    private static byte[] filled(int value) {
        return filled(value, 32);
    }

    private static byte[] filled(int value, int length) {
        byte[] bytes = new byte[length];
        java.util.Arrays.fill(bytes, (byte) value);
        return bytes;
    }

    @Test
    void roundTripsAndFitsTheColumn() {
        Sealed sealed = cipher.encrypt(secret, account);

        assertThat(sealed.data()).hasSize(48);
        assertThat(sealed.keyVersion()).isEqualTo(1);
        assertThat(cipher.decrypt(sealed, account)).isEqualTo(secret);
    }

    @Test
    void sameSecretGivesDifferentCiphertexts() {
        assertThat(cipher.encrypt(secret, account).data())
                .isNotEqualTo(cipher.encrypt(secret, account).data());
    }

    @Test
    void secretCopiedToAnotherAccountIsUnreadable() {
        Sealed sealed = cipher.encrypt(secret, account);

        assertThatThrownBy(() -> cipher.decrypt(sealed, UUID.randomUUID())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void alteredCiphertextIsRefused() {
        Sealed sealed = cipher.encrypt(secret, account);
        sealed.data()[20] ^= 1;

        assertThatThrownBy(() -> cipher.decrypt(sealed, account)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void unknownKeyVersionIsRefused() {
        Sealed sealed = cipher.encrypt(secret, account);

        assertThatThrownBy(() -> cipher.decrypt(new Sealed(sealed.data(), 9), account))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("version 9");
    }

    @Test
    void rotationKeepsOldValuesReadableAndEncryptsWithTheNewKey() {
        Sealed old = cipher.encrypt(secret, account);
        var rotated = new SecretCipher(Map.of(1, KEY_1, 2, KEY_2), 2);

        assertThat(rotated.decrypt(old, account)).isEqualTo(secret);
        Sealed fresh = rotated.encrypt(secret, account);
        assertThat(fresh.keyVersion()).isEqualTo(2);
        assertThatThrownBy(() -> cipher.decrypt(fresh, account)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesToStartWithoutTheActiveKeyOrWithAShortKey() {
        assertThatThrownBy(() -> new SecretCipher(Map.of(1, KEY_1), 2))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IDENTITY_SECRETS_KEY_2");
        assertThatThrownBy(() -> new SecretCipher(Map.of(1, new byte[16]), 1))
                .isInstanceOf(IllegalStateException.class);
    }
}
