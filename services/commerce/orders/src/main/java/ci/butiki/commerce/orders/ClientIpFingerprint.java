package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.IpFingerprints;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Empreinte HMAC-SHA256 (hexadécimale) de l'adresse IP d'une commande : permet de repérer une même adresse sans que
 * l'adresse elle-même sorte de Commerce ni soit gardée.
 */
public class ClientIpFingerprint implements IpFingerprints {

    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    ClientIpFingerprint(String key) {
        this.key = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    /** @return l'empreinte, ou null sans adresse */
    @Override
    public String of(String ip) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(ip.strip().getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", e);
        }
    }
}
