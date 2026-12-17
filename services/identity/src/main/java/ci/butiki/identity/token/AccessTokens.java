package ci.butiki.identity.token;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.account.ShopMembership;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

/**
 * Émet les jetons d'accès : JWT signés en RS256, de courte durée, vérifiables par n'importe quel service avec la
 * seule clé publique (aucun appel à Identité).
 *
 * <pre>
 * sub      identifiant du compte
 * sid      session (appareil) : sert à révoquer une session avant l'expiration du jeton
 * roles    CUSTOMER, plus SHOP_OWNER/SHOP_STAFF pour la boutique du jeton, plus SUPPORT/ADMIN
 * shop_id  boutique du jeton, absente pour un simple acheteur
 * auth_time connexion qui a ouvert la session : un renouvellement ne la change pas
 * </pre>
 */
@Component
public class AccessTokens {

    public static final String ROLES = "roles";
    public static final String SHOP_ID = "shop_id";
    public static final String SESSION_ID = "sid";
    public static final String AUTH_TIME = "auth_time";

    /** Jeton signé et date d'expiration, pour la durée du cookie. */
    public record AccessToken(String value, Instant expiresAt) {}

    private final JwtProperties properties;
    private final SigningKeys keys;
    private final JwtEncoder encoder;
    private final Clock clock;

    AccessTokens(JwtProperties properties, SigningKeys keys, Clock clock) {
        this.properties = properties;
        this.keys = keys;
        // Seule la clé de signature est donnée à l'encodeur : il ne peut pas choisir une clé retirée.
        this.encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(keys.signing())));
        this.clock = clock;
    }

    public AccessToken issue(Account account, UUID sessionId, Optional<ShopMembership> shop, Instant authTime) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.accessTokenTtl());

        EnumSet<Role> roles = EnumSet.copyOf(account.globalRoles());
        shop.ifPresent(m -> roles.add(m.role()));

        var claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .audience(List.of(properties.audience()))
                .subject(account.id().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(SESSION_ID, sessionId.toString())
                .claim(AUTH_TIME, authTime.getEpochSecond())
                .claim(ROLES, roles.stream().map(Role::name).toList());
        shop.ifPresent(m -> claims.claim(SHOP_ID, m.shopId().toString()));

        var header = JwsHeader.with(SignatureAlgorithm.RS256)
                .keyId(keys.signing().getKeyID())
                .type("JWT")
                .build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims.build()))
                .getTokenValue();
        return new AccessToken(value, expiresAt);
    }
}
