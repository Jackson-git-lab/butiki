package ci.butiki.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Routes d'administration : adresse autorisée, puis rôle de plateforme et second facteur, avec Caddy devant. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.gateway.access-token.issuer=" + TestTokens.ISSUER,
            "butiki.gateway.admin.allowed-ips=10.9.0.0/16, 203.0.113.7",
            "TRUSTED_PROXIES=1"
        })
@Import(TestcontainersConfiguration.class)
class AdminAccessTest {

    private static final String PATH = "/admin/accounts/42/platform-role";
    private static final String VPN = "10.9.4.2";
    private static final List<String> FULL = List.of("sms", "otp", "mfa");

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    int port;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("IDENTITY_URL", FakeService::url);
        registry.add("COMMERCE_URL", FakeService::url);
        registry.add("PAYMENTS_URL", FakeService::url);
        registry.add("butiki.gateway.access-token.jwk-set-uri", TestTokens::jwksUri);
    }

    private static String staff(String role, List<String> amr) {
        return TestTokens.token(c -> c.claim("roles", List.of("CUSTOMER", role)).claim("amr", amr));
    }

    private HttpResponse<String> get(String path, String ip, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("X-Forwarded-For", ip);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void addressOutsideTheListGets404EvenWithAValidAdminToken() throws Exception {
        assertThat(get(PATH, "198.51.100.9", staff("ADMIN", FULL)).statusCode()).isEqualTo(404);
        assertThat(get(PATH, "198.51.100.9", null).statusCode()).isEqualTo(404);
        assertThat(get(PATH, "198.51.100.9", "pas.un.jeton").statusCode()).isEqualTo(404);
        assertThat(get("/api/admin/accounts", "198.51.100.9", null).statusCode())
                .isEqualTo(404);
    }

    @Test
    void allowedAddressWithoutTokenIsAskedToSignIn() throws Exception {
        var response = get(PATH, VPN, null);
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("\"code\":\"auth.required\"");
    }

    @Test
    void customerAndShopTokensAreForbidden() throws Exception {
        for (String token :
                List.of(TestTokens.token(List.of("CUSTOMER")), TestTokens.token(List.of("CUSTOMER", "SHOP_OWNER")))) {
            var response = get(PATH, "203.0.113.7", token);
            assertThat(response.statusCode()).isEqualTo(403);
            assertThat(response.body()).contains("\"code\":\"auth.forbidden\"");
        }
    }

    @Test
    void platformRoleWithoutTheSecondFactorIsForbidden() throws Exception {
        assertThat(get(PATH, VPN, staff("ADMIN", List.of("sms"))).statusCode()).isEqualTo(403);
        assertThat(get(PATH, VPN, TestTokens.token(c -> c.claim("roles", List.of("CUSTOMER", "SUPPORT"))))
                        .statusCode())
                .isEqualTo(403);
    }

    @Test
    void supportAndAdminWithTheSecondFactorGoThrough() throws Exception {
        assertThat(get(PATH, VPN, staff("SUPPORT", FULL)).statusCode()).isEqualTo(200);
        assertThat(get(PATH, VPN, staff("ADMIN", FULL)).statusCode()).isEqualTo(200);
    }

    @Test
    void paymentsAdministrationFollowsTheSameRules() throws Exception {
        String path = "/admin/payments/summary";
        assertThat(get(path, "198.51.100.9", staff("ADMIN", FULL)).statusCode()).isEqualTo(404);
        assertThat(get(path, VPN, null).statusCode()).isEqualTo(401);
        assertThat(get(path, VPN, staff("SUPPORT", FULL)).statusCode()).isEqualTo(200);
    }

    @Test
    void supportViewsOfCommerceFollowTheSameRules() throws Exception {
        for (String path : List.of("/admin/orders/s/o", "/admin/plans", "/admin/reports", "/admin/overview")) {
            assertThat(get(path, "198.51.100.9", staff("SUPPORT", FULL)).statusCode())
                    .isEqualTo(404);
            assertThat(get(path, VPN, TestTokens.token(List.of("CUSTOMER", "SHOP_OWNER")))
                            .statusCode())
                    .isEqualTo(403);
            assertThat(get(path, VPN, staff("SUPPORT", FULL)).statusCode()).isEqualTo(200);
        }
    }

    @Test
    void otherRoutesAreNotAffected() throws Exception {
        assertThat(get("/shops/42", "198.51.100.9", null).statusCode()).isEqualTo(200);
    }
}
