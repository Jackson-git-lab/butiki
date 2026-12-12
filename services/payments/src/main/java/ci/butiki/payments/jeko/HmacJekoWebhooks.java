package ci.butiki.payments.jeko;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * HMAC-SHA256 du corps brut, en hexadécimal, comparé en temps constant. La signature ne porte pas d'horodatage : un
 * appel rejoué passe, le traitement doit donc revérifier l'état chez Jèko et être idempotent.
 */
class HmacJekoWebhooks implements JekoWebhooks {

    private static final String ALGORITHM = "HmacSHA256";

    @Override
    public boolean verify(byte[] body, String signature, String secret) {
        if (secret == null || secret.isBlank() || body == null || signature == null) {
            return false;
        }
        byte[] received;
        try {
            received = HexFormat.of().parseHex(signature);
        } catch (IllegalArgumentException e) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            return MessageDigest.isEqual(mac.doFinal(body), received);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", e);
        }
    }
}
