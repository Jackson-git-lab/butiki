package ci.butiki.identity.mfa;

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
 * Chiffre les secrets TOTP rangés en base (AES-256-GCM, nonce aléatoire de 96 bits). Un secret de 20 octets donne
 * 48 octets : nonce, secret, étiquette.
 *
 * <p>Le compte et le nom de la colonne sont des données associées : un secret recopié sur la ligne d'un autre compte
 * ne se déchiffre pas. Chaque valeur porte la version de la clé qui l'a chiffrée, ce qui permet de changer de clé
 * sans interruption (voir {@link SecretRotation}).
 */
public class SecretCipher {

    /** Secret chiffré et version de la clé utilisée. */
    public record Sealed(byte[] data, int keyVersion) {

        @Override
        public String toString() {
            return "Sealed[keyVersion=" + keyVersion + "]";
        }
    }

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String COLUMN = "totp_secret";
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
            throw new IllegalStateException("Aucune clé maître pour la version " + activeVersion
                    + " (IDENTITY_SECRETS_KEY_" + activeVersion + ")");
        }
        this.keys = Map.copyOf(parsed);
        this.activeVersion = activeVersion;
    }

    /** Version de la clé qui chiffre les nouvelles valeurs. */
    public int activeVersion() {
        return activeVersion;
    }

    public Sealed encrypt(byte[] secret, UUID accountId) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, keys.get(activeVersion), nonce, accountId);
            byte[] encrypted = cipher.doFinal(secret);
            byte[] data = Arrays.copyOf(nonce, NONCE_BYTES + encrypted.length);
            System.arraycopy(encrypted, 0, data, NONCE_BYTES, encrypted.length);
            return new Sealed(data, activeVersion);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Chiffrement impossible", e);
        }
    }

    public byte[] decrypt(Sealed sealed, UUID accountId) {
        SecretKey key = keys.get(sealed.keyVersion());
        if (key == null) {
            throw new IllegalStateException("Clé maître inconnue : version " + sealed.keyVersion());
        }
        byte[] data = sealed.data();
        if (data.length < NONCE_BYTES + TAG_BITS / 8) {
            throw new IllegalStateException("Secret chiffré tronqué");
        }
        try {
            Cipher cipher = cipher(Cipher.DECRYPT_MODE, key, Arrays.copyOf(data, NONCE_BYTES), accountId);
            return cipher.doFinal(data, NONCE_BYTES, data.length - NONCE_BYTES);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Secret illisible : valeur altérée, déplacée ou clé différente", e);
        }
    }

    private static Cipher cipher(int mode, SecretKey key, byte[] nonce, UUID accountId)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        // L'identifiant a une longueur fixe : la concaténation n'est pas ambiguë.
        cipher.updateAAD((accountId + ":" + COLUMN).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
