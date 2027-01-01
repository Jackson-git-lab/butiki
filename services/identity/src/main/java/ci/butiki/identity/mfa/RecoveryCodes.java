package ci.butiki.identity.mfa;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Codes de secours : dix codes {@code XXXXX-XXXXX} à usage unique, pour qui a perdu son téléphone. L'alphabet est
 * celui de Base32 sans {@code 0 O 1 I}, que l'on confond à la lecture. Seule l'empreinte HMAC-SHA256 est gardée :
 * 49 bits ne se protègent pas d'un simple SHA-256, d'où la clé secrète.
 */
public class RecoveryCodes {

    public static final int COUNT = 10;

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ234567";
    private static final int HALF = 5;

    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    RecoveryCodes(String hmacKey) {
        this.key = new SecretKeySpec(hmacKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** Dix codes neufs, tous différents. */
    public List<String> generate() {
        List<String> codes = new ArrayList<>();
        while (codes.size() < COUNT) {
            String code = randomGroup() + "-" + randomGroup();
            if (!codes.contains(code)) {
                codes.add(code);
            }
        }
        return codes;
    }

    /**
     * Forme comparée : majuscules, sans tiret ni espace. Vide si la saisie ne peut pas être un code (mauvaise
     * longueur ou caractère hors alphabet).
     */
    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String clean = input.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (clean.length() != 2 * HALF) {
            return "";
        }
        for (int i = 0; i < clean.length(); i++) {
            if (ALPHABET.indexOf(clean.charAt(i)) < 0) {
                return "";
            }
        }
        return clean;
    }

    /** Empreinte (32 octets) d'un code déjà normalisé ; le compte y entre : un code ne vaut que pour lui. */
    byte[] hash(UUID accountId, String normalizedCode) {
        return hmac("recovery:" + accountId + ":" + normalizedCode);
    }

    /** Empreinte d'une adresse IP pour le journal de sécurité : l'adresse elle-même n'est jamais gardée. */
    public byte[] ipHash(String ip) {
        return hmac("ip:" + ip);
    }

    /** Empreinte d'une adresse cherchée par l'équipe : le journal des recherches ne garde qu'elle. */
    public byte[] emailSearchHash(String email) {
        return hmac("account-search:" + email);
    }

    private String randomGroup() {
        StringBuilder group = new StringBuilder(HALF);
        for (int i = 0; i < HALF; i++) {
            group.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return group.toString();
    }

    private byte[] hmac(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
