package ci.butiki.commerce.orders;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Code court du lien de suivi envoyé par message : HMAC-SHA256 de la commande, réduit à 12 caractères alphanumériques
 * (environ 71 bits). Il se recalcule à chaque message à partir d'une clé que seuls Commerce et Notifications
 * connaissent : il n'a donc à être ni transmis dans un événement ni enregistré en clair.
 *
 * <p>Notifications fait le même calcul (TrackingLinks) : les deux tests partagent le même exemple.
 */
final class TrackingCodes {

    static final int LENGTH = 12;

    private static final String ALGORITHM = "HmacSHA256";
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final Pattern WELL_FORMED = Pattern.compile("[A-Za-z0-9]{" + LENGTH + "}");

    private final SecretKeySpec key;

    TrackingCodes(String secret) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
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

    static boolean wellFormed(String code) {
        return code != null && WELL_FORMED.matcher(code).matches();
    }
}
