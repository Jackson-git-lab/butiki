package ci.butiki.commerce.orders;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Jeton qui ouvre la page de paiement d'une commande : {@code base64url(orderId) + "." + base64url(mac)}, où mac est
 * le HMAC-SHA256 des 16 octets de l'identifiant, réduit à 128 bits. Rien n'est enregistré : Paiements, qui partage la
 * clé, refait le calcul.
 */
@Component
class PaymentTokens {

    private static final String ALGORITHM = "HmacSHA256";
    private static final int MAC_BYTES = 16;

    private final SecretKeySpec key;

    PaymentTokens(OnlinePaymentProperties properties) {
        this.key = new SecretKeySpec(properties.linkKey().getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    String issue(UUID orderId) {
        byte[] id = ByteBuffer.allocate(16)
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
}
