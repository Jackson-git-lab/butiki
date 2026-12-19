package ci.butiki.identity.mfa;

import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.OptionalLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Mot de passe à usage unique basé sur le temps : RFC 6238 (TOTP) sur la troncature de la RFC 4226 (HOTP), HMAC-SHA1,
 * 6 chiffres, pas de 30 secondes : les réglages que toutes les applications d'authentification comprennent.
 */
public final class Totp {

    public static final int SECRET_BYTES = 20;
    public static final int DIGITS = 6;
    public static final long STEP_SECONDS = 30;

    private static final int MODULO = 1_000_000;

    private Totp() {}

    /** Numéro du pas de 30 secondes qui contient {@code at}. */
    public static long stepAt(Instant at) {
        return Math.floorDiv(at.getEpochSecond(), STEP_SECONDS);
    }

    /** Code HOTP (RFC 4226) du compteur donné. */
    public static String code(byte[] secret, long counter) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] hash =
                    mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(counter).array());
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            return ("%0" + DIGITS + "d").formatted(binary % MODULO);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Pas auquel {@code candidate} correspond parmi le pas courant et ses deux voisins (une demi-minute de décalage
     * d'horloge tolérée de chaque côté), ou vide. Les trois pas sont toujours calculés et comparés en temps
     * constant : la durée ne dit pas lequel a réussi.
     */
    public static OptionalLong verify(byte[] secret, String candidate, Instant now) {
        if (candidate == null || !candidate.matches("\\d{" + DIGITS + "}")) {
            return OptionalLong.empty();
        }
        byte[] given = candidate.getBytes(StandardCharsets.US_ASCII);
        long current = stepAt(now);
        long matched = 0;
        boolean found = false;
        for (long step = current - 1; step <= current + 1; step++) {
            boolean equal = MessageDigest.isEqual(code(secret, step).getBytes(StandardCharsets.US_ASCII), given);
            if (equal) {
                matched = step;
                found = true;
            }
        }
        return found ? OptionalLong.of(matched) : OptionalLong.empty();
    }

    /** Adresse {@code otpauth://} que l'application d'authentification lit (code QR ou saisie). */
    public static String otpauthUri(String issuer, String label, byte[] secret) {
        String encodedIssuer = encode(issuer);
        return "otpauth://totp/" + encodedIssuer + ":" + encode(label) + "?secret=" + Base32.encode(secret) + "&issuer="
                + encodedIssuer + "&algorithm=SHA1&digits=" + DIGITS + "&period=" + STEP_SECONDS;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
