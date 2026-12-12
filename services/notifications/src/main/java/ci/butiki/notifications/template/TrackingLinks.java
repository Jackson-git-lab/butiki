package ci.butiki.notifications.template;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Lien de suivi court d'une commande. Le code est un HMAC-SHA256 de la commande réduit à 12 caractères alphanumériques,
 * le même calcul que Commerce (TrackingCodes), qui n'en garde que l'empreinte : il n'est ni transmis ni enregistré,
 * on le recalcule au moment d'écrire le message.
 */
class TrackingLinks {

    static final int LENGTH = 12;

    private static final String ALGORITHM = "HmacSHA256";
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

    private final String pattern;
    private final SecretKeySpec key;

    TrackingLinks(String pattern, String secret) {
        this.pattern = pattern;
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    String link(UUID shopId, UUID orderId, String slug) {
        return pattern.replace("{slug}", slug).replace("{code}", code(shopId, orderId));
    }

    String code(UUID shopId, UUID orderId) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            byte[] digest = mac.doFinal((shopId + ":" + orderId).getBytes(StandardCharsets.UTF_8));
            BigInteger value = new BigInteger(1, digest);
            BigInteger base = BigInteger.valueOf(ALPHABET.length());
            StringBuilder code = new StringBuilder(LENGTH);
            for (int i = 0; i < LENGTH; i++) {
                BigInteger[] parts = value.divideAndRemainder(base);
                code.append(ALPHABET.charAt(parts[1].intValue()));
                value = parts[0];
            }
            return code.toString();
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", e);
        }
    }
}
