package ci.butiki.identity.otp;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Génère les codes et calcule leurs empreintes.
 *
 * <p>Un code à 6 chiffres n'a qu'un million de valeurs : un simple SHA-256 se casse en une seconde. L'empreinte est
 * donc un HMAC avec une clé secrète absente de Valkey : une copie de Valkey ne suffit pas à retrouver les codes.
 */
@Component
class OtpHasher {

    private static final HexFormat HEX = HexFormat.of();

    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    OtpHasher(OtpProperties properties) {
        if (properties.hmacKey() == null || properties.hmacKey().length() < 16) {
            throw new IllegalStateException("butiki.otp.hmac-key doit faire au moins 16 caractères");
        }
        this.key = new SecretKeySpec(properties.hmacKey().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** Code à 6 chiffres, zéros en tête compris (« 004217 »). */
    String newCode() {
        return "%06d".formatted(random.nextInt(1_000_000));
    }

    /** Identifiant du numéro ou de l'adresse e-mail dans les clés Valkey. */
    String addressKey(Channel channel, String address) {
        return hmac(channel.name().toLowerCase(Locale.ROOT) + ":" + address).substring(0, 32);
    }

    /** Le numéro ou l'adresse entre dans l'empreinte : un code ne vaut que pour qui l'a reçu. */
    String codeHash(String address, String code) {
        return hmac("code:" + address + ":" + code);
    }

    /** Comparaison en temps constant : la durée ne révèle pas combien de caractères correspondent. */
    static boolean matches(String expected, String actual) {
        return expected != null
                && actual != null
                && MessageDigest.isEqual(
                        expected.getBytes(StandardCharsets.US_ASCII), actual.getBytes(StandardCharsets.US_ASCII));
    }

    private String hmac(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HEX.formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
