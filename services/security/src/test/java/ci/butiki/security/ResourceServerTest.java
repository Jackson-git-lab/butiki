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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Un service qui n'a que la clé publique, lue au JWKS : ce que font Commerce, Paiements et Notifications. */
@SpringBootTest(
        classes = ResourceServerTest.App.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.security.issuer=" + TestTokens.ISSUER,
            "butiki.security.audience=butiki",
            "butiki.security.public-paths=/public/**"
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
