package ci.butiki.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Un service qui n'a que la clé publique, lue au JWKS : ce que font Commerce, Paiements et Notifications. */
@SpringBootTest(
        classes = ResourceServerTest.App.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.security.issuer=" + TestTokens.ISSUER,
            "butiki.security.audience=butiki",
            "butiki.security.public-paths=/public/**, /webhooks/**",
            "butiki.security.optional-auth-paths=/orders",
            "butiki.security.csrf.ignored-paths=/webhooks/**"
        })
class ResourceServerTest {

    /** Les classes imbriquées d'un test ne sont pas scannées : on importe les contrôleurs. */
    @SpringBootApplication
    @Import(Endpoints.class)
    static class App {}

    @RestController
    static class Endpoints {

        @GetMapping("/public/ping")
        String ping() {
            return "pong";
        }

        @PostMapping("/public/login")
        String login() {
            return "ok";
        }

        @PostMapping("/notes")
        String note() {
            return "ok";
        }

        @PostMapping("/orders")
        String order(@AuthenticationPrincipal Jwt jwt) {
            return jwt == null ? "invite" : jwt.getSubject();
        }

        @PostMapping("/webhooks/wave")
        String webhook() {
            return "ok";
        }

        @GetMapping("/csrf")
        String csrf(CsrfToken token) {
            return token.getToken();
        }

        @GetMapping("/me")
        Map<String, Object> me(@AuthenticationPrincipal Jwt jwt) {
            return Map.of("sub", jwt.getSubject());
        }

        @GetMapping("/admin")
        @PreAuthorize("hasRole('ADMIN')")
        String admin() {
            return "ok";
        }

        @GetMapping("/shops/{shopId}")
        @PreAuthorize("@shopAccess.canManage(#shopId)")
        String shop(@PathVariable UUID shopId) {
            return "ok";
        }

        @GetMapping("/shops/{shopId}/billing")
        @PreAuthorize("@shopAccess.owns(#shopId)")
        String billing(@PathVariable UUID shopId) {
            return "ok";
        }
    }

    @DynamicPropertySource
    static void jwks(DynamicPropertyRegistry registry) {
        registry.add("butiki.security.jwk-set-uri", TestTokens::jwksUri);
    }

    private static final UUID SHOP = UUID.randomUUID();

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    int port;

    @Test
    void withoutTokenIsUnauthorized() throws Exception {
        var response = get("/me", null);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("WWW-Authenticate")).hasValue("Bearer");
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
        assertThat(response.body())
                .isEqualTo("{\"type\":\"about:blank\",\"title\":\"Connexion requise\",\"status\":401,"
                        + "\"code\":\"auth.required\"}");
    }

    @Test
    void acceptsTokenFromCookieOrHeader() throws Exception {
        String token = TestTokens.token(c -> c.subject("01a2509d-812a-7196-a369-8a99c75fb82d"));

        var fromCookie = get("/me", "butiki_access=" + token);
        assertThat(fromCookie.statusCode()).isEqualTo(200);
        assertThat(fromCookie.body()).contains("01a2509d-812a-7196-a369-8a99c75fb82d");

        var fromHeader = http.send(
                HttpRequest.newBuilder(uri("/me"))
                        .header("Authorization", "Bearer " + token)
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(fromHeader.statusCode()).isEqualTo(200);
    }

    @Test
    void rejectsExpiredForgedOrMisdirectedTokens() throws Exception {
        Instant past = Instant.now().minus(Duration.ofHours(1));
        var refused = List.of(
                TestTokens.token(
                        c -> c.issueTime(Date.from(past.minusSeconds(900))).expirationTime(Date.from(past))),
                TestTokens.sign(TestTokens.OTHER_KEY, TestTokens.validClaims().build()),
                TestTokens.unsigned(),
                TestTokens.token(c -> c.issuer("https://ailleurs.test")),
                TestTokens.token(c -> c.audience("autre-application")),
                "pas.un.jeton");

        for (String token : refused) {
            var response = get("/me", "butiki_access=" + token);
            assertThat(response.statusCode()).as(token).isEqualTo(401);
            assertThat(response.body()).contains("\"code\":\"auth.invalid-token\"");
            assertThat(response.headers().firstValue("WWW-Authenticate"))
                    .hasValueSatisfying(h -> assertThat(h).contains("invalid_token"));
        }
    }

    @Test
    void publicPathsIgnoreTokens() throws Exception {
        assertThat(get("/public/ping", null).statusCode()).isEqualTo(200);
        assertThat(get("/public/ping", "butiki_access=perime").statusCode())
                .as("un vieux cookie n'empêche pas d'accéder aux pages publiques")
                .isEqualTo(200);
    }

    @Test
    void rolesComeFromTheToken() throws Exception {
        var customer = get("/admin", "butiki_access=" + TestTokens.token(List.of("CUSTOMER")));
        assertThat(customer.statusCode()).isEqualTo(403);
        assertThat(customer.body()).contains("\"code\":\"auth.forbidden\"");

        assertThat(get("/admin", "butiki_access=" + TestTokens.token(List.of("CUSTOMER", "ADMIN")))
                        .statusCode())
                .isEqualTo(200);
    }

    @Test
    void shopRolesOnlyApplyToTheShopOfTheToken() throws Exception {
        String staff = TestTokens.token(
                c -> c.claim("roles", List.of("CUSTOMER", "SHOP_STAFF")).claim("shop_id", SHOP.toString()));
        String owner = TestTokens.token(
                c -> c.claim("roles", List.of("CUSTOMER", "SHOP_OWNER")).claim("shop_id", SHOP.toString()));
        String customerOfShop = TestTokens.token(c -> c.claim("shop_id", SHOP.toString()));

        assertThat(get("/shops/" + SHOP, "butiki_access=" + staff).statusCode()).isEqualTo(200);
        assertThat(get("/shops/" + UUID.randomUUID(), "butiki_access=" + owner).statusCode())
                .as("autre boutique")
                .isEqualTo(403);
        assertThat(get("/shops/" + SHOP, "butiki_access=" + customerOfShop).statusCode())
                .as("shop_id sans rôle de boutique")
                .isEqualTo(403);

        assertThat(get("/shops/" + SHOP + "/billing", "butiki_access=" + staff).statusCode())
                .as("facturation réservée au propriétaire")
                .isEqualTo(403);
        assertThat(get("/shops/" + SHOP + "/billing", "butiki_access=" + owner).statusCode())
                .isEqualTo(200);
    }

    @Test
    void postFromTheBrowserNeedsTheCsrfToken() throws Exception {
        String session = "butiki_access=" + TestTokens.token(List.of("CUSTOMER"));

        var withoutToken = post("/notes", session, null);
        assertThat(withoutToken.statusCode()).isEqualTo(403);
        assertThat(withoutToken.body()).contains("\"code\":\"auth.csrf\"");

        assertThat(post("/notes", session + "; XSRF-TOKEN=abc", "autre").statusCode())
                .as("l'en-tête doit recopier le cookie")
                .isEqualTo(403);
        assertThat(post("/notes", session, "abc").statusCode())
                .as("un en-tête sans cookie ne prouve rien")
                .isEqualTo(403);

        assertThat(post("/notes", session + "; XSRF-TOKEN=abc", "abc").statusCode())
                .isEqualTo(200);
    }

    @Test
    void publicPostsAreProtectedToo() throws Exception {
        assertThat(post("/public/login", null, null).statusCode())
                .as("sinon un autre site pourrait connecter le visiteur à son propre compte")
                .isEqualTo(403);
        assertThat(post("/public/login", "XSRF-TOKEN=abc", "abc").statusCode()).isEqualTo(200);
    }

    @Test
    void bearerHeaderAndWebhooksNeedNoCsrfToken() throws Exception {
        var bearer = http.send(
                HttpRequest.newBuilder(uri("/notes"))
                        .header("Authorization", "Bearer " + TestTokens.token(List.of("CUSTOMER")))
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(bearer.statusCode()).isEqualTo(200);

        assertThat(post("/webhooks/wave", null, null).statusCode()).isEqualTo(200);
    }

    @Test
    void optionalAuthPathsAcceptGuestsAndReadTheTokenWhenPresent() throws Exception {
        var guest = post("/orders", null, null);
        assertThat(guest.statusCode()).as("pas de cookie, donc rien à protéger").isEqualTo(200);
        assertThat(guest.body()).isEqualTo("invite");

        String subject = "01a2509d-812a-7196-a369-8a99c75fb82d";
        String token = TestTokens.token(c -> c.subject(subject));
        var bearer = http.send(
                HttpRequest.newBuilder(uri("/orders"))
                        .header("Authorization", "Bearer " + token)
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(bearer.statusCode()).isEqualTo(200);
        assertThat(bearer.body()).isEqualTo(subject);

        String session = "butiki_access=" + token;
        assertThat(post("/orders", session, null).statusCode())
                .as("avec le cookie de session, le jeton CSRF est exigé")
                .isEqualTo(403);
        var withCsrf = post("/orders", session + "; XSRF-TOKEN=abc", "abc");
        assertThat(withCsrf.statusCode()).isEqualTo(200);
        assertThat(withCsrf.body()).isEqualTo(subject);
    }

    @Test
    void invalidTokenOnOptionalAuthPathIsRefusedNotTreatedAsGuest() throws Exception {
        var response = http.send(
                HttpRequest.newBuilder(uri("/orders"))
                        .header("Authorization", "Bearer pas.un.jeton")
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("\"code\":\"auth.invalid-token\"");
    }

    @Test
    void csrfCookieIsReadableByTheFront() throws Exception {
        var response = get("/csrf", "butiki_access=" + TestTokens.token(List.of("CUSTOMER")));

        assertThat(response.statusCode()).isEqualTo(200);
        String cookie = response.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(cookie)
                .startsWith("XSRF-TOKEN=" + response.body() + ";")
                .contains("Path=/", "Secure", "SameSite=Lax")
                .doesNotContain("HttpOnly");

        var again = get("/csrf", "butiki_access=" + TestTokens.token(List.of("CUSTOMER")) + "; XSRF-TOKEN=abc");
        assertThat(again.body()).as("le jeton existant est gardé").isEqualTo("abc");
        assertThat(again.headers().firstValue("Set-Cookie")).isEmpty();
    }

    @Test
    void withoutOptionalAuthPathsNoRequestMatches() {
        var properties = new ResourceServerProperties(null, null, null, null, null, null);

        RequestMatcher optional = ResourceServerAutoConfiguration.optionalAuthPaths(properties);

        assertThat(optional.matches(new MockHttpServletRequest("POST", "/orders")))
                .isFalse();
    }

    private HttpResponse<String> post(String path, String cookie, String csrfHeader) throws Exception {
        var request = HttpRequest.newBuilder(uri(path)).POST(HttpRequest.BodyPublishers.noBody());
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        if (csrfHeader != null) {
            request.header("X-XSRF-TOKEN", csrfHeader);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String cookie) throws Exception {
        var request = HttpRequest.newBuilder(uri(path));
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
