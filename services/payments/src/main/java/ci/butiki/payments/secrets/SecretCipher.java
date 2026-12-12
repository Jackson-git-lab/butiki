package ci.butiki.payments.secrets;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Chiffre les secrets rangés en base (AES-256-GCM, nonce aléatoire de 96 bits).
 *
 * <p>La boutique et le nom de la colonne sont des données associées : une valeur recopiée sur une autre ligne ou dans
 * une autre colonne ne se déchiffre pas.
 */
public class SecretCipher {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final Map<Integer, SecretKey> keys;
    private final int activeVersion;
    private final SecureRandom random = new SecureRandom();

    SecretCipher(Map<Integer, byte[]> rawKeys, int activeVersion) {
        Map<Integer, SecretKey> parsed = new HashMap<>();
        rawKeys.forEach((version, raw) -> {
            if (raw.length != KEY_BYTES) {
                throw new IllegalStateException("Clé maître version " + version + " : 32 octets attendus");
            }
            parsed.put(version, new SecretKeySpec(raw, "AES"));
        });
        if (!parsed.containsKey(activeVersion)) {
            throw new IllegalStateException(
                    "Aucune clé maître pour la version " + activeVersion + " (PAYMENTS_SECRETS_KEY)");
        }
        this.keys = Map.copyOf(parsed);
        this.activeVersion = activeVersion;
    }

    /** Version de la clé qui chiffre les nouvelles valeurs. */
    public int activeVersion() {
        return activeVersion;
    }

    public EncryptedSecret encrypt(String secret, UUID shopId, String column) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, keys.get(activeVersion), nonce, shopId, column);
            byte[] encrypted = cipher.doFinal(secret.getBytes(StandardCharsets.UTF_8));
            byte[] data = Arrays.copyOf(nonce, NONCE_BYTES + encrypted.length);
            System.arraycopy(encrypted, 0, data, NONCE_BYTES, encrypted.length);
            return new EncryptedSecret(data, activeVersion);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Chiffrement impossible", e);
        }
    }

    public String decrypt(EncryptedSecret secret, UUID shopId, String column) {
        SecretKey key = keys.get(secret.keyVersion());
        if (key == null) {
            throw new IllegalStateException("Clé maître inconnue : version " + secret.keyVersion());
        }
        byte[] data = secret.data();
        if (data.length < NONCE_BYTES + TAG_BITS / 8) {
            throw new IllegalStateException("Secret chiffré tronqué");
        }
        try {
            Cipher cipher = cipher(Cipher.DECRYPT_MODE, key, Arrays.copyOf(data, NONCE_BYTES), shopId, column);
            return new String(cipher.doFinal(data, NONCE_BYTES, data.length - NONCE_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Secret illisible : valeur altérée, déplacée ou clé différente", e);
        }
    }

    private static Cipher cipher(int mode, SecretKey key, byte[] nonce, UUID shopId, String column)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        // L'identifiant a une longueur fixe : la concaténation n'est pas ambiguë.
        cipher.updateAAD((shopId + ":" + column).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
