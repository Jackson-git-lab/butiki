package ci.butiki.identity.google;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.ExternalLogin;
import ci.butiki.identity.account.ExternalLoginRepository;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.util.UriComponentsBuilder;

/** Connexion avec Google de bout en bout, face à un faux Google qui signe de vrais jetons d'identité. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class GoogleFlowTest {

    private static final FakeGoogle GOOGLE = new FakeGoogle();
    private static final String REDIRECT_URI = "http://localhost:5174/api/auth/google/callback";

    @DynamicPropertySource
    static void google(DynamicPropertyRegistry registry) {
        registry.add("butiki.google.client-id", () -> FakeGoogle.CLIENT_ID);
        registry.add("butiki.google.client-secret", () -> "secret-de-test");
        registry.add("butiki.google.redirect-uri", () -> REDIRECT_URI);
        registry.add("butiki.google.token-uri", () -> GOOGLE.url("/token"));
        registry.add("butiki.google.jwk-set-uri", () -> GOOGLE.url("/certs"));
    }

    /** Pas de suivi des redirections : on lit chaque Location. */
    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    int port;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    AccountRepository accounts;

    @Autowired
    ExternalLoginRepository externalLogins;

    @BeforeEach
    void clean() throws Exception {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        GOOGLE.reset();
    }

    private HttpResponse<String> get(String pathAndQuery) throws Exception {
        return get(pathAndQuery, null);
    }

    private HttpResponse<String> get(String pathAndQuery, String cookie) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + pathAndQuery));
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static boolean opensASession(HttpResponse<?> response) {
        return response.headers().allValues("Set-Cookie").stream().anyMatch(c -> c.startsWith("butiki_access="));
    }

    private static String location(HttpResponse<?> response) {
        return response.headers().firstValue("Location").orElseThrow();
    }

    private static String param(String url, String name) {
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst(name);
    }

    /** Démarre la connexion : state, nonce, URL de Google et cookie gardé par le navigateur. */
    private String[] start(String redirect) throws Exception {
        var started = get("/auth/google" + (redirect == null ? "" : "?redirect=" + redirect));
        assertThat(started.statusCode()).isEqualTo(302);
        String google = location(started);
        String cookie = started.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
        return new String[] {param(google, "state"), param(google, "nonce"), google, cookie};
    }

    private HttpResponse<String> callback(String[] started) throws Exception {
        return callback(started[0], started[3]);
    }

    private HttpResponse<String> callback(String state, String cookie) throws Exception {
        return get("/auth/google/callback?code=code-de-google&state=" + state, cookie);
    }

    @Test
    void sendsToGoogleWithStateNonceAndPkce() throws Exception {
        String google = start("/commandes")[2];

        assertThat(google).startsWith("https://accounts.google.com/o/oauth2/v2/auth?");
        assertThat(param(google, "client_id")).isEqualTo(FakeGoogle.CLIENT_ID);
        assertThat(param(google, "response_type")).isEqualTo("code");
        assertThat(URLDecoder.decode(param(google, "redirect_uri"), StandardCharsets.UTF_8))
                .isEqualTo(REDIRECT_URI);
        assertThat(URLDecoder.decode(param(google, "scope"), StandardCharsets.UTF_8))
                .contains("openid", "email", "profile");
        assertThat(param(google, "code_challenge_method")).isEqualTo("S256");
        assertThat(param(google, "state")).hasSizeGreaterThanOrEqualTo(43);
        assertThat(param(google, "nonce")).hasSizeGreaterThanOrEqualTo(43);
    }

    @Test
    void bindsTheReturnToTheBrowserWithAShortLivedCookie() throws Exception {
        var started = get("/auth/google");

        String state = param(location(started), "state");
        assertThat(started.headers().allValues("Set-Cookie"))
                .singleElement()
                .satisfies(c -> assertThat(c)
                        .startsWith("butiki_google_state=" + GoogleSignIn.s256(state) + ";")
                        .contains(
                                "Path=/api/auth/google/callback", "Max-Age=600", "HttpOnly", "Secure", "SameSite=Lax"));
    }

    @Test
    void refusesAReturnWithoutTheCookieOrWithAnotherOne() throws Exception {
        String[] attacker = start(null);
        String[] victim = start(null);
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", attacker[1]));

        for (String cookie : new String[] {null, victim[3]}) {
            var back = callback(attacker[0], cookie);
            assertThat(location(back)).isEqualTo("/?auth_error=google.invalid-state");
            assertThat(opensASession(back)).isFalse();
        }
        assertThat(accounts.count()).isZero();

        // Le refus n'a pas consommé l'état du navigateur qui l'a créé.
        var own = callback(attacker);
        assertThat(opensASession(own)).isTrue();
        assertThat(own.headers().allValues("Set-Cookie"))
                .anySatisfy(
                        c -> assertThat(c).startsWith("butiki_google_state=;").contains("Max-Age=0"));
    }

    @Test
    void firstSignInCreatesAccountThenReturnsToThePage() throws Exception {
        String[] started = start("/commandes");
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", started[1]));

        var back = callback(started);

        assertThat(back.statusCode()).isEqualTo(302);
        assertThat(location(back)).isEqualTo("/commandes");
        assertThat(back.headers().allValues("Set-Cookie"))
                .anySatisfy(c -> assertThat(c).startsWith("butiki_access="))
                .anySatisfy(c -> assertThat(c).startsWith("butiki_refresh="));
        assertThat(back.headers().firstValue("Cache-Control")).hasValue("no-store");

        var link = externalLogins.findById(new ExternalLogin.Id(ExternalLogin.Provider.GOOGLE, "google-sub-1"));
        assertThat(link).isPresent();
        assertThat(accounts.findById(link.get().accountId())).get().satisfies(a -> {
            assertThat(a.email()).hasValue("awa.kone@gmail.com");
            assertThat(a.isEmailVerified()).isTrue();
            assertThat(a.displayName()).hasValue("Awa Koné");
        });

        // Le code est échangé de serveur à serveur avec le secret et le vérificateur PKCE.
        assertThat(GOOGLE.lastAuthorization).startsWith("Basic ");
        assertThat(GOOGLE.lastTokenRequest)
                .containsEntry("grant_type", "authorization_code")
                .containsEntry("code", "code-de-google")
                .containsEntry("redirect_uri", REDIRECT_URI);
        assertThat(GoogleSignIn.s256(GOOGLE.lastTokenRequest.get("code_verifier")))
                .isEqualTo(param(started[2], "code_challenge"));
    }

    @Test
    void sameGoogleAccountFindsTheSameButikiAccountEvenIfEmailChanged() throws Exception {
        String[] first = start(null);
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", first[1]));
        callback(first);
        UUID id = externalLogins
                .findById(new ExternalLogin.Id(ExternalLogin.Provider.GOOGLE, "google-sub-1"))
                .orElseThrow()
                .accountId();

        String[] second = start(null);
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", second[1]).claim("email", "awa.nouvelle@gmail.com"));
        assertThat(location(callback(second))).isEqualTo("/");

        assertThat(accounts.count()).isEqualTo(1);
        assertThat(accounts.findById(id))
                .get()
                .satisfies(a -> assertThat(a.email()).hasValue("awa.kone@gmail.com"));
    }

    @Test
    void linksToExistingAccountWithTheSameVerifiedEmail() throws Exception {
        Account existing = accounts.save(Account.withEmail("Awa.Kone@gmail.com"));
        String[] started = start(null);
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", started[1]));

        assertThat(location(callback(started))).isEqualTo("/");

        assertThat(accounts.count()).isEqualTo(1);
        assertThat(externalLogins
                        .findById(new ExternalLogin.Id(ExternalLogin.Provider.GOOGLE, "google-sub-1"))
                        .orElseThrow()
                        .accountId())
                .isEqualTo(existing.id());
        assertThat(accounts.findById(existing.id()))
                .get()
                .satisfies(a -> assertThat(a.isEmailVerified()).isTrue());
    }

    @Test
    void accountWithSecondFactorGetsARestrictedSession() throws Exception {
        Account existing = accounts.save(Account.withEmail("awa.kone@gmail.com"));
        jdbc.update(
                "insert into identity.totp_credentials (account_id, secret_ciphertext, key_version, confirmed_at)"
                        + " values (?, decode(repeat('00', 48), 'hex'), 1, now())",
                existing.id());
        String[] started = start(null);
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", started[1]));

        var back = callback(started);

        String access = back.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("butiki_access="))
                .findFirst()
                .orElseThrow()
                .split(";")[0]
                .substring("butiki_access=".length());
        String payload = new String(Base64.getUrlDecoder().decode(access.split("\\.")[1]), StandardCharsets.UTF_8);
        assertThat(payload).contains("\"roles\":[\"CUSTOMER\"]").contains("\"amr\":[\"google\"]");
        assertThat(jdbc.queryForObject("select amr::text from identity.sessions", String.class))
                .isEqualTo("{google}");
    }

    @Test
    void refusesUnverifiedEmail() throws Exception {
        accounts.save(Account.withEmail("awa.kone@gmail.com"));
        String[] started = start("/commandes");
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", started[1]).claim("email_verified", false));

        var back = callback(started);

        assertThat(location(back)).isEqualTo("/commandes?auth_error=google.email-unverified");
        assertThat(opensASession(back)).isFalse();
        assertThat(externalLogins.count()).isZero();
    }

    @Test
    void stateIsSingleUse() throws Exception {
        String[] started = start(null);
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", started[1]));
        assertThat(opensASession(callback(started))).isTrue();

        var replayed = callback(started);
        assertThat(location(replayed)).isEqualTo("/?auth_error=google.invalid-state");
        assertThat(opensASession(replayed)).isFalse();

        var invented = callback("etat-invente", "butiki_google_state=" + GoogleSignIn.s256("etat-invente"));
        assertThat(location(invented)).isEqualTo("/?auth_error=google.invalid-state");
    }

    @Test
    void refusesIdTokenForAnotherConnection() throws Exception {
        String[] started = start(null);
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", "autre-nonce"));

        assertThat(location(callback(started))).isEqualTo("/?auth_error=google.failed");
        assertThat(accounts.count()).isZero();
    }

    @Test
    void refusesIdTokenForAnotherApplication() throws Exception {
        String[] started = start(null);
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", started[1]).audience("autre-application"));

        assertThat(location(callback(started))).isEqualTo("/?auth_error=google.failed");
        assertThat(accounts.count()).isZero();
    }

    @Test
    void refusesIdTokenFromAnotherIssuer() throws Exception {
        String[] started = start(null);
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", started[1]).issuer("https://faux-google.com"));

        assertThat(location(callback(started))).isEqualTo("/?auth_error=google.failed");
    }

    @Test
    void refusesIdTokenNotSignedByGoogle() throws Exception {
        String[] started = start(null);
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", started[1]));
        GOOGLE.signWithUnknownKey();

        assertThat(location(callback(started))).isEqualTo("/?auth_error=google.failed");
        assertThat(accounts.count()).isZero();
    }

    @Test
    void cancelledAtGoogleReturnsToThePage() throws Exception {
        String[] started = start("/commandes");

        var back = get("/auth/google/callback?error=access_denied&state=" + started[0], started[3]);

        assertThat(location(back)).isEqualTo("/commandes?auth_error=google.cancelled");
    }

    @Test
    void neverRedirectsToAnotherSite() throws Exception {
        String[] started = start("//faux-butiki.com/connexion");
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", started[1]));

        assertThat(location(callback(started))).isEqualTo("/");
    }

    @Test
    void suspendedAccountCannotSignIn() throws Exception {
        Account account = Account.withEmail("awa.kone@gmail.com");
        account.suspend();
        accounts.save(account);
        String[] started = start(null);
        GOOGLE.nextIdToken(claims -> claims.claim("nonce", started[1]));

        assertThat(location(callback(started))).isEqualTo("/?auth_error=account.suspended");
    }
}
