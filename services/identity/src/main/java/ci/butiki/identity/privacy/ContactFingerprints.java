package ci.butiki.identity.privacy;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Empreinte HMAC-SHA256 d'un contact, sous la clé des empreintes d'Identité : le préfixe la sépare des autres usages de
 * cette clé. Sans la clé, on ne peut pas retrouver un numéro en essayant toutes les valeurs.
 */
@Component
class ContactFingerprints {

    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    ContactFingerprints(@Value("${butiki.mfa.recovery-hmac-key}") String key) {
        this.key = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    byte[] of(String kind, String contact) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(("banned-contact:" + kind + ":" + contact).getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
