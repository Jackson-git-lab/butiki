package ci.butiki.notifications;

import ci.butiki.observability.Masking;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Empreinte et repère d'un destinataire. Une fois le message envoyé, le numéro est effacé : on garde l'empreinte
 * (HMAC-SHA256 avec une clé de configuration, pour retrouver les messages d'un numéro donné au support) et un repère
 * masqué comme dans les journaux (« ***78 »).
 */
public class RecipientHasher {

    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    public RecipientHasher(String secret) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    public byte[] hash(String recipient) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(recipient.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", e);
        }
    }

    public String hint(String recipient) {
        return Masking.mask(recipient);
    }
}
