package ci.butiki.payments.payment;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Jeton qui ouvre la page de paiement d'une commande, calculé comme dans Commerce :
 * {@code base64url(orderId) + "." + base64url(mac)}, où mac est le HMAC-SHA256 des 16 octets de l'identifiant, réduit
 * à 128 bits.
 */
@Component
class PaymentTokens {

    private static final String ALGORITHM = "HmacSHA256";
    private static final int ID_BYTES = 16;
    private static final int MAC_BYTES = 16;
    private static final int LENGTH = 45;

    private final SecretKeySpec key;

    PaymentTokens(PaymentProperties properties) {
        this.key = new SecretKeySpec(properties.linkKey().getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    String issue(UUID orderId) {
        byte[] id = ByteBuffer.allocate(ID_BYTES)
                .putLong(orderId.getMostSignificantBits())
                .putLong(orderId.getLeastSignificantBits())
                .array();
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            var encoder = Base64.getUrlEncoder().withoutPadding();
            return encoder.encodeToString(id) + "." + encoder.encodeToString(Arrays.copyOf(mac.doFinal(id), MAC_BYTES));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", e);
        }
    }

    /** La commande désignée par un jeton authentique ; vide pour tout autre texte. */
    Optional<UUID> orderId(String token) {
        if (token.length() != LENGTH || token.indexOf('.') < 0) {
            return Optional.empty();
        }
        byte[] id;
        try {
            id = Base64.getUrlDecoder().decode(token.substring(0, token.indexOf('.')));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (id.length != ID_BYTES) {
            return Optional.empty();
        }
        ByteBuffer buffer = ByteBuffer.wrap(id);
        UUID orderId = new UUID(buffer.getLong(), buffer.getLong());
        boolean genuine = MessageDigest.isEqual(
                issue(orderId).getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
        return genuine ? Optional.of(orderId) : Optional.empty();
    }
}
