package ci.butiki.identity.token;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.account.ShopMembership;
import ci.butiki.security.ResourceServerAutoConfiguration;
import ci.butiki.security.ShopAccess;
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
 * roles    CUSTOMER, plus SHOP_OWNER/SHOP_STAFF pour la boutique du jeton, plus SUPPORT/ADMIN seulement si la
 *          session a saisi le second facteur (amr contient mfa), avec un jeton de 5 min au lieu de 15 ;
 *          CUSTOMER seul tant qu'une session n'a pas saisi le second facteur du compte (session restreinte), et
 *          toujours pour une session ouverte depuis une vitrine
 * shop_id  boutique du jeton, absente pour un simple acheteur et pour une session restreinte
 * shop_permissions  permissions d'un employé dans cette boutique ; absent pour le propriétaire. Le jeton d'un employé
 *          dure 5 min, comme celui de l'équipe Butiki
 * mfa_pending vrai tant qu'un second facteur reste à saisir : un autre service, qui ne sait pas si le compte en a
 *          un, refuse alors ce qui est réservé à une session complète ; absent sinon
 * auth_time dernière authentification forte : la connexion, ou la dernière élévation par TOTP ; un renouvellement
 *          ne la change pas
 * amr      méthodes d'authentification (RFC 8176 : sms, otp pour le TOTP, mfa ; locales : email, google,
 *          recovery pour un code de secours), par exemple ["sms","otp","mfa"] ; absente des jetons d'avant
 * </pre>
 */
@Component
public class AccessTokens {

    public static final String ROLES = "roles";
    public static final String SHOP_ID = "shop_id";
    public static final String SHOP_PERMISSIONS = ShopAccess.SHOP_PERMISSIONS;
    public static final String SESSION_ID = "sid";
    public static final String AUTH_TIME = "auth_time";
    public static final String AMR = "amr";
    public static final String MFA_PENDING = ResourceServerAutoConfiguration.MFA_PENDING;
    private static final String MFA = "mfa";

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
        return issue(account, sessionId, shop, authTime, List.of(), false, false);
    }

    public AccessToken issue(
            Account account,
            UUID sessionId,
            Optional<ShopMembership> shop,
            Instant authTime,
            List<String> amr,
            boolean restricted) {
        return issue(account, sessionId, shop, authTime, amr, restricted, false);
    }

    /**
     * @param restricted session de vitrine ou dont le second facteur n'a pas été saisi : le jeton ne porte que le rôle
     *     CUSTOMER et aucune boutique
     * @param secondFactorPending le compte a un second facteur que la session n'a pas saisi
     */
    public AccessToken issue(
            Account account,
            UUID sessionId,
            Optional<ShopMembership> shop,
            Instant authTime,
            List<String> amr,
            boolean restricted,
            boolean secondFactorPending) {
        Instant now = clock.instant();

        EnumSet<Role> roles = restricted ? EnumSet.of(Role.CUSTOMER) : EnumSet.copyOf(account.globalRoles());
        // Le rôle de l'équipe Butiki n'est donné qu'à une session complète (second facteur saisi) ; sans lui, jeton
        // d'acheteur ordinaire. Un tel jeton vit moins longtemps.
        boolean platform = account.platformRole().isPresent() && !restricted && amr.contains(MFA);
        if (!platform) {
            roles.remove(Role.SUPPORT);
            roles.remove(Role.ADMIN);
        }
        Optional<ShopMembership> shopOfToken = restricted ? Optional.empty() : shop;
        // Un employé peut être retiré à tout moment : si la passerelle ne le sait pas, son jeton s'éteint vite.
        boolean staff = shopOfToken.map(m -> m.role() == Role.SHOP_STAFF).orElse(false);
        Instant expiresAt =
                now.plus(platform || staff ? properties.platformAccessTokenTtl() : properties.accessTokenTtl());
        shopOfToken.ifPresent(m -> roles.add(m.role()));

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
        if (!amr.isEmpty()) {
            claims.claim(AMR, amr);
        }
        if (secondFactorPending) {
            claims.claim(MFA_PENDING, true);
        }
        shopOfToken.ifPresent(m -> claims.claim(SHOP_ID, m.shopId().toString()));
        if (staff) {
            claims.claim(
                    SHOP_PERMISSIONS,
                    shopOfToken.get().staffPermissions().stream()
                            .map(Enum::name)
                            .toList());
        }

        var header = JwsHeader.with(SignatureAlgorithm.RS256)
                .keyId(keys.signing().getKeyID())
                .type("JWT")
                .build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims.build()))
                .getTokenValue();
        return new AccessToken(value, expiresAt);
    }
}
