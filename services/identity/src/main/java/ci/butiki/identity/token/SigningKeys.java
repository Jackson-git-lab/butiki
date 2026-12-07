package ci.butiki.identity.token;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Clés RSA des jetons d'accès : une clé privée qui signe, et les clés publiques publiées dans le JWKS.
 *
 * <p>Chaque clé est désignée par son {@code kid}, l'empreinte RFC 7638 de sa partie publique. Pour changer de clé
 * sans déconnecter personne : on publie la nouvelle clé, on signe avec elle, et l'ancienne reste dans
 * {@code retired-public-keys} le temps que les derniers jetons qu'elle a signés expirent (15 min).
 */
@Component
public class SigningKeys {

    private static final Logger log = LoggerFactory.getLogger(SigningKeys.class);
    private static final int MIN_KEY_SIZE = 2048;

    private final RSAKey signing;
    private final JWKSet publicKeys;

    SigningKeys(JwtProperties properties) {
        this.signing =
                properties.signingKey() == null || properties.signingKey().isBlank()
                        ? ephemeral()
                        : privateKey(properties.signingKey());

        List<JWK> published = new ArrayList<>();
        published.add(signing.toPublicJWK());
        properties.retiredPublicKeys().stream().map(SigningKeys::publicKey).forEach(published::add);
        this.publicKeys = new JWKSet(published);
    }

    /** Clé privée de signature (avec son {@code kid}). */
    public RSAKey signing() {
        return signing;
    }

    /** Clés publiques seules : c'est ce que sert {@code /.well-known/jwks.json}. */
    public JWKSet publicKeys() {
        return publicKeys;
    }

    private static RSAKey ephemeral() {
        log.warn("butiki.jwt.signing-key absente : clé éphémère générée, les jetons ne survivront pas au redémarrage."
                + " À ne jamais faire hors du développement.");
        try {
            return new RSAKeyGenerator(MIN_KEY_SIZE)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .keyIDFromThumbprint(true)
                    .generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    static RSAKey privateKey(String pem) {
        try {
            KeyFactory rsa = KeyFactory.getInstance("RSA");
            var key = (RSAPrivateCrtKey) rsa.generatePrivate(new PKCS8EncodedKeySpec(der(pem, "PRIVATE KEY")));
            var publicKey =
                    (RSAPublicKey) rsa.generatePublic(new RSAPublicKeySpec(key.getModulus(), key.getPublicExponent()));
            return withThumbprint(new RSAKey.Builder(publicKey).privateKey(key));
        } catch (GeneralSecurityException | ClassCastException e) {
            throw new IllegalStateException("butiki.jwt.signing-key n'est pas une clé privée RSA PKCS#8 lisible", e);
        }
    }

    static RSAKey publicKey(String pem) {
        try {
            var key = (RSAPublicKey)
                    KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der(pem, "PUBLIC KEY")));
            return withThumbprint(new RSAKey.Builder(key));
        } catch (GeneralSecurityException | ClassCastException e) {
            throw new IllegalStateException("butiki.jwt.retired-public-keys contient une clé publique illisible", e);
        }
    }

    private static RSAKey withThumbprint(RSAKey.Builder builder) {
        RSAKey key =
                builder.keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256).build();
        if (key.size() < MIN_KEY_SIZE) {
            throw new IllegalStateException("Clé RSA de " + key.size() + " bits : " + MIN_KEY_SIZE + " au minimum");
        }
        try {
            return new RSAKey.Builder(key).keyIDFromThumbprint().build();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] der(String pem, String type) throws GeneralSecurityException {
        String begin = "-----BEGIN " + type + "-----";
        String end = "-----END " + type + "-----";
        int from = pem.indexOf(begin);
        int to = pem.indexOf(end);
        if (from < 0 || to < from) {
            throw new GeneralSecurityException("bloc PEM « " + type + " » introuvable");
        }
        String body = pem.substring(from + begin.length(), to).replaceAll("\\s", "");
        try {
            return Base64.getDecoder().decode(body);
        } catch (IllegalArgumentException e) {
            throw new GeneralSecurityException("PEM mal encodé", e);
        }
    }
}
