package ci.butiki.payments.account;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/** Jeton du lien d'annulation : la boutique et 128 bits aléatoires. Seule son empreinte est gardée. */
record CancelToken(UUID shopId, String value) {

    private static final Base64.Encoder ENCODING = Base64.getUrlEncoder().withoutPadding();
    private static final SecureRandom RANDOM = new SecureRandom();

    static CancelToken create(UUID shopId) {
        byte[] secret = new byte[16];
        RANDOM.nextBytes(secret);
        byte[] shop = ByteBuffer.allocate(16)
                .putLong(shopId.getMostSignificantBits())
                .putLong(shopId.getLeastSignificantBits())
                .array();
        return new CancelToken(shopId, ENCODING.encodeToString(shop) + "." + ENCODING.encodeToString(secret));
    }

    static Optional<CancelToken> parse(String value) {
        if (value == null || value.length() != 45 || value.charAt(22) != '.') {
            return Optional.empty();
        }
        try {
            ByteBuffer shop = ByteBuffer.wrap(Base64.getUrlDecoder().decode(value.substring(0, 22)));
            return Optional.of(new CancelToken(new UUID(shop.getLong(), shop.getLong()), value));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    String hash() {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String toString() {
        return "CancelToken[***]";
    }
}
