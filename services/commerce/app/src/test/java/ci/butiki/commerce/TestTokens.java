package ci.butiki.commerce;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Jetons d'accès signés pour les tests, comme ceux d'Identité. Commerce les vérifie avec la clé publique fournie
 * ici ({@link JWKSource}) au lieu de la lire au JWKS d'Identité.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestTokens {

    private static final RSAKey KEY = generate();

    @Bean
    JWKSource<SecurityContext> testKeys() {
        return new ImmutableJWKSet<>(new JWKSet(KEY.toPublicJWK()));
    }

    @Bean
    Issuer testTokenIssuer(@Value("${butiki.security.issuer}") String issuer) {
        return new Issuer(issuer);
    }

    public record Issuer(String issuer) {

        /** Simple compte connecté, sans boutique. */
        public String customer(UUID accountId) {
            return sign(accountId, List.of("CUSTOMER"), null);
        }

        public String owner(UUID accountId, UUID shopId) {
            return sign(accountId, List.of("CUSTOMER", "SHOP_OWNER"), shopId);
        }

        /** Propriétaire dont la dernière authentification remonte à {@code authTime}. */
        public String owner(UUID accountId, UUID shopId, Instant authTime) {
            return sign(accountId, List.of("CUSTOMER", "SHOP_OWNER"), shopId, authTime, null);
        }

        /** Équipe Butiki, sans boutique. */
        public String admin(UUID accountId) {
            return sign(accountId, List.of("CUSTOMER", "ADMIN"), null);
        }

        /** Employé de la boutique ; sans permission, il n'a accès à rien. */
        public String staff(UUID accountId, UUID shopId, String... permissions) {
            return sign(
                    accountId, List.of("CUSTOMER", "SHOP_STAFF"), shopId, Instant.now(), null, List.of(permissions));
        }

        /** Équipe Butiki : {@code role} SUPPORT ou ADMIN, avec ou sans validation en deux étapes, connecté à {@code authTime}. */
        public String platform(UUID accountId, String role, boolean mfa, Instant authTime) {
            return sign(accountId, List.of(role), null, authTime, mfa ? List.of("pwd", "mfa") : List.of("pwd"));
        }

        private String sign(UUID accountId, List<String> roles, UUID shopId) {
            return sign(accountId, roles, shopId, Instant.now(), null);
        }

        private String sign(UUID accountId, List<String> roles, UUID shopId, Instant authTime, List<String> amr) {
            return sign(accountId, roles, shopId, authTime, amr, null);
        }

        private String sign(
                UUID accountId,
                List<String> roles,
                UUID shopId,
                Instant authTime,
                List<String> amr,
                List<String> permissions) {
            Instant now = Instant.now();
            var claims = new JWTClaimsSet.Builder()
                    .issuer(issuer)
                    .audience("butiki")
                    .subject(accountId.toString())
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(300)))
                    .claim("sid", UUID.randomUUID().toString())
                    .claim("auth_time", authTime.getEpochSecond())
                    .claim("roles", roles);
            if (shopId != null) {
                claims.claim("shop_id", shopId.toString());
            }
            if (permissions != null) {
                claims.claim("shop_permissions", permissions);
            }
            if (amr != null) {
                claims.claim("amr", amr);
            }
            try {
                var jwt = new SignedJWT(
                        new JWSHeader.Builder(JWSAlgorithm.RS256)
                                .keyID(KEY.getKeyID())
                                .build(),
                        claims.build());
                jwt.sign(new RSASSASigner(KEY));
                return jwt.serialize();
            } catch (JOSEException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static RSAKey generate() {
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
