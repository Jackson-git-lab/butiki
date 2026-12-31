package ci.butiki.identity.google;

import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.Emails;
import ci.butiki.identity.account.ExternalLogin;
import ci.butiki.identity.account.ExternalLoginRepository;
import ci.butiki.identity.google.GoogleRejectedException.Reason;
import ci.butiki.identity.google.GoogleStateStore.Pending;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenDecoderFactory;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationExchange;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponse;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Connexion avec Google (OpenID Connect, flux « code d'autorisation » avec PKCE).
 *
 * <ol>
 *   <li>{@link #start} : on renvoie le navigateur chez Google avec un {@code state}, un {@code nonce} et le défi PKCE.
 *       Le navigateur garde l'empreinte du {@code state} : un retour ouvert dans un autre navigateur est refusé.
 *   <li>Google renvoie le navigateur avec un code ; {@link #complete} échange ce code contre un jeton d'identité, de
 *       serveur à serveur, puis vérifie sa signature (clés publiques de Google), {@code iss}, {@code aud},
 *       l'expiration et le {@code nonce}.
 *   <li>Le compte est retrouvé par l'identifiant Google ({@code sub}), sinon par l'adresse e-mail si Google l'a
 *       vérifiée, sinon il est créé. Ensuite, ce sont nos propres jetons qui servent, pas ceux de Google.
 * </ol>
 */
@Service
public class GoogleSignIn {

    /** Connexion réussie ; {@code returnPath} est la page où renvoyer l'utilisateur. */
    public record GoogleSignedIn(UUID accountId, boolean newAccount, String returnPath) {}

    /** Départ vers Google ; {@code stateFingerprint} reste dans le navigateur qui a commencé la connexion. */
    public record Started(URI location, String stateFingerprint) {}

    private static final Logger log = LoggerFactory.getLogger(GoogleSignIn.class);
    private static final String[] SCOPES = {"openid", "email", "profile"};

    private final GoogleProperties properties;
    private final GoogleStateStore states;
    private final OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> tokenClient;
    private final OidcIdTokenDecoderFactory idTokenDecoders = new OidcIdTokenDecoderFactory();
    private final AccountRepository accounts;
    private final ExternalLoginRepository externalLogins;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final ClientRegistration registration;

    GoogleSignIn(
            GoogleProperties properties,
            GoogleStateStore states,
            OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> tokenClient,
            AccountRepository accounts,
            ExternalLoginRepository externalLogins,
            TransactionTemplate transaction,
            Clock clock) {
        this.properties = properties;
        this.states = states;
        this.tokenClient = tokenClient;
        this.accounts = accounts;
        this.externalLogins = externalLogins;
        this.transaction = transaction;
        this.clock = clock;
        this.registration = properties.enabled() ? registration(properties) : null;
    }

    /** Adresse de la page de connexion de Google, et ce qui lie son retour à ce navigateur. */
    public Started start(String rawReturnPath) {
        String returnPath = ReturnPaths.sanitize(rawReturnPath);
        if (registration == null) {
            throw new GoogleRejectedException(Reason.UNAVAILABLE, returnPath);
        }
        String state = randomToken();
        var pending = new Pending(randomToken(), randomToken(), returnPath);
        states.save(state, pending, properties.stateTtl());
        URI location = URI.create(authorizationRequest(state, pending).getAuthorizationRequestUri());
        return new Started(location, s256(state));
    }

    public GoogleSignedIn complete(String code, String state, String error, String stateFingerprint) {
        // Contrôlé avant de consommer l'état : un autre navigateur ne peut pas non plus le brûler.
        Pending pending =
                sameBrowser(state, stateFingerprint) ? states.take(state).orElse(null) : null;
        if (pending == null) {
            throw new GoogleRejectedException(Reason.INVALID_STATE, "/");
        }
        String returnPath = pending.returnPath();
        if (error != null) {
            // access_denied : l'utilisateur a cliqué sur « Annuler » chez Google.
            throw new GoogleRejectedException(
                    "access_denied".equals(error) ? Reason.CANCELLED : Reason.FAILED, returnPath);
        }
        if (code == null || code.isBlank() || registration == null) {
            throw new GoogleRejectedException(Reason.FAILED, returnPath);
        }

        Jwt idToken = exchange(code, state, pending);
        if (!pending.nonce().equals(idToken.getClaimAsString(OidcParameterNames.NONCE))) {
            // Le jeton d'identité n'a pas été émis pour cette connexion : il est rejoué.
            throw new GoogleRejectedException(Reason.FAILED, returnPath);
        }
        return transaction.execute(status -> signIn(idToken, returnPath));
    }

    private static boolean sameBrowser(String state, String stateFingerprint) {
        return state != null
                && stateFingerprint != null
                && MessageDigest.isEqual(
                        s256(state).getBytes(StandardCharsets.US_ASCII),
                        stateFingerprint.getBytes(StandardCharsets.US_ASCII));
    }

    private Jwt exchange(String code, String state, Pending pending) {
        var request = authorizationRequest(state, pending);
        var response = OAuth2AuthorizationResponse.success(code)
                .redirectUri(properties.redirectUri())
                .state(state)
                .build();
        try {
            OAuth2AccessTokenResponse tokens = tokenClient.getTokenResponse(new OAuth2AuthorizationCodeGrantRequest(
                    registration, new OAuth2AuthorizationExchange(request, response)));
            Object idToken = tokens.getAdditionalParameters().get(OidcParameterNames.ID_TOKEN);
            if (!(idToken instanceof String value)) {
                throw new GoogleRejectedException(Reason.FAILED, pending.returnPath());
            }
            return idTokenDecoders.createDecoder(registration).decode(value);
        } catch (OAuth2AuthorizationException | JwtException e) {
            log.warn("Connexion Google refusée : {}", e.getMessage());
            throw new GoogleRejectedException(Reason.FAILED, pending.returnPath(), e);
        }
    }

    private GoogleSignedIn signIn(Jwt idToken, String returnPath) {
        var googleId = new ExternalLogin.Id(ExternalLogin.Provider.GOOGLE, idToken.getSubject());
        var linked = externalLogins.findById(googleId);
        if (linked.isPresent()) {
            Account account = accounts.findById(linked.get().accountId()).orElseThrow();
            rejectIfSuspended(account, returnPath);
            return new GoogleSignedIn(account.id(), false, returnPath);
        }

        // Premier passage avec ce compte Google : on ne rattache à un compte existant que sur une adresse
        // vérifiée par Google, sinon n'importe qui pourrait prendre le compte d'une adresse qu'il ne possède pas.
        String rawEmail = idToken.getClaimAsString("email");
        if (rawEmail == null || !Boolean.TRUE.equals(idToken.getClaimAsBoolean("email_verified"))) {
            throw new GoogleRejectedException(Reason.EMAIL_UNVERIFIED, returnPath);
        }
        String email = Emails.normalize(rawEmail);
        var existing = accounts.findByEmail(email);
        Account account = existing.orElseGet(() -> Account.withEmail(email));
        rejectIfSuspended(account, returnPath);
        if (!account.isEmailVerified()) {
            account.markEmailVerified(clock.instant());
        }
        if (account.displayName().isEmpty()) {
            account.rename(idToken.getClaimAsString("name"));
        }
        Account saved = accounts.save(account);
        externalLogins.save(new ExternalLogin(ExternalLogin.Provider.GOOGLE, idToken.getSubject(), saved.id()));
        return new GoogleSignedIn(saved.id(), existing.isEmpty(), returnPath);
    }

    private static void rejectIfSuspended(Account account, String returnPath) {
        if (account.isBeingErased()) {
            throw new GoogleRejectedException(Reason.ACCOUNT_ERASING, returnPath);
        }
        if (!account.isActive()) {
            throw new GoogleRejectedException(Reason.ACCOUNT_SUSPENDED, returnPath);
        }
    }

    /** Reconstruite à l'identique au retour : l'échange du code renvoie la même adresse et le vérificateur PKCE. */
    private OAuth2AuthorizationRequest authorizationRequest(String state, Pending pending) {
        return OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(properties.authorizationUri())
                .clientId(properties.clientId())
                .redirectUri(properties.redirectUri())
                .scopes(Set.of(SCOPES))
                .state(state)
                .additionalParameters(Map.of(
                        OidcParameterNames.NONCE,
                        pending.nonce(),
                        PkceParameterNames.CODE_CHALLENGE,
                        s256(pending.codeVerifier()),
                        PkceParameterNames.CODE_CHALLENGE_METHOD,
                        "S256",
                        // Laisse choisir le compte quand plusieurs sont ouverts sur l'appareil.
                        "prompt",
                        "select_account"))
                .attributes(Map.of(PkceParameterNames.CODE_VERIFIER, pending.codeVerifier()))
                .build();
    }

    private static ClientRegistration registration(GoogleProperties p) {
        return ClientRegistration.withRegistrationId("google")
                .clientId(p.clientId())
                .clientSecret(p.clientSecret())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri(p.redirectUri())
                .scope(SCOPES)
                .authorizationUri(p.authorizationUri())
                .tokenUri(p.tokenUri())
                .jwkSetUri(p.jwkSetUri())
                .issuerUri(p.issuer())
                .userNameAttributeName("sub")
                .clientName("Google")
                .build();
    }

    /** 256 bits aléatoires en Base64 URL : impossible à deviner. */
    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String s256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
