package ci.butiki.commerce.subscriptions;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Lien de renouvellement : {@code base64url(boutique, début de la période due) + "." + base64url(mac)}, où mac est le
 * HMAC-SHA256 de ces 24 octets, réduit à 128 bits, avec la clé {@code RENEWAL_LINK_KEY}. Le jeton ne désigne que la
 * période à payer : une fois payée, il ne correspond plus à rien. Rien n'est enregistré.
 */
class RenewalLinks {

    private static final String ALGORITHM = "HmacSHA256";
    private static final int PAYLOAD_BYTES = 24;
    private static final int MAC_BYTES = 16;
    private static final int LENGTH = 32 + 1 + 22;

    /** @param periodStart début de la période due, à la seconde */
    record Link(UUID shopId, Instant periodStart) {}

    private final SecretKeySpec key;

    RenewalLinks(String linkKey) {
        this.key = new SecretKeySpec(linkKey.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    String issue(UUID shopId, Instant periodStart) {
        byte[] payload = ByteBuffer.allocate(PAYLOAD_BYTES)
                .putLong(shopId.getMostSignificantBits())
                .putLong(shopId.getLeastSignificantBits())
                .putLong(periodStart.getEpochSecond())
                .array();
        var encoder = Base64.getUrlEncoder().withoutPadding();
        return encoder.encodeToString(payload) + "." + encoder.encodeToString(mac(payload));
    }

    /** La période désignée par un jeton authentique ; vide pour tout autre texte. */
    Optional<Link> verify(String token) {
        if (token == null || token.length() != LENGTH || token.indexOf('.') != 32) {
            return Optional.empty();
        }
        byte[] payload;
        byte[] presented;
        try {
            payload = Base64.getUrlDecoder().decode(token.substring(0, 32));
            presented = Base64.getUrlDecoder().decode(token.substring(33));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (payload.length != PAYLOAD_BYTES || !MessageDigest.isEqual(mac(payload), presented)) {
            return Optional.empty();
        }
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        UUID shopId = new UUID(buffer.getLong(), buffer.getLong());
        return Optional.of(new Link(shopId, Instant.ofEpochSecond(buffer.getLong())));
    }

    private byte[] mac(byte[] payload) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return Arrays.copyOf(mac.doFinal(payload), MAC_BYTES);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", e);
        }
    }
}
