package ci.butiki.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class GatewayApplicationTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    int port;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("IDENTITY_URL", () -> FakeService.url("identity"));
        registry.add("COMMERCE_URL", () -> FakeService.url("commerce"));
        registry.add("PAYMENTS_URL", () -> FakeService.url("payments"));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder get(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    @Test
    void healthIsUp() throws Exception {
        var response = send(get("/actuator/health"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"");
    }

    @ParameterizedTest
    @CsvSource({
        "/auth/otp, identity",
        "/.well-known/jwks.json, identity",
        "/me, identity",
        "/me/phone, identity",
        "/me/consents, identity",
        "/me/export, identity",
        "/orders/mine/export, commerce",
        "/payments/mine/export, payments",
        "/shops/42, commerce",
        "/orders/7, commerce",
        "/payments/3, payments",
        "/payments/public/jeton/attempts, payments",
        "/shops/42/payment-account, payments",
        "/shops/42/payouts, payments",
        "/shops/42/refunds, payments",
        "/shops/42/transactions/7, payments",
        "/webhooks/jeko/42, payments"
    })
    void routesEachPrefixToItsService(String path, String service) throws Exception {
        var response = send(get(path));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).startsWith("path=" + path + " service=" + service + " ");
    }

    /** Les appels entre services ne passent jamais par la passerelle. */
    @Test
    void neverRoutesInternalPaths() throws Exception {
        assertThat(send(get("/internal/me/subject?part=ORDERS")).statusCode()).isEqualTo(404);
    }

    @Test
    void forwardsTraceContextToServices() throws Exception {
        var response = send(get("/shops/42"));

        // En-tête W3C traceparent : version 00, identifiant de trace (32 hex), de span (16 hex), options (2 hex).
        assertThat(response.body()).containsPattern("traceparent=00-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2} ");
    }

    @Test
    void exposesMetricsForPrometheus() throws Exception {
        send(get("/shops/42"));

        var response = send(get("/actuator/prometheus"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains("http_server_requests_seconds_bucket")
                .contains("application=\"gateway\"");
    }

    @Test
    void unknownPathIsNotFound() throws Exception {
        assertThat(send(get("/admin/secret")).statusCode()).isEqualTo(404);
    }

    @Test
    void sendsClientIpToServicesAndIgnoresForgedValue() throws Exception {
        var response = send(get("/auth/otp").header(ClientIpFilter.HEADER, "203.0.113.9"));

        assertThat(response.body())
                .containsPattern(" client=(127\\.0\\.0\\.1|0:0:0:0:0:0:0:1) ")
                .doesNotContain("203.0.113.9");
    }

    @Test
    void createsCorrelationIdAndSendsItBothWays() throws Exception {
        var response = send(get("/auth/otp"));

        String id = response.headers().firstValue(CorrelationIdFilter.HEADER).orElseThrow();
        assertThat(id).matches("[0-9a-f-]{36}");
        assertThat(response.body()).endsWith("correlation=" + id);
    }

    @Test
    void keepsWellFormedCorrelationId() throws Exception {
        var response = send(get("/auth/otp").header(CorrelationIdFilter.HEADER, "caddy-1234abcd"));

        assertThat(response.headers().firstValue(CorrelationIdFilter.HEADER)).hasValue("caddy-1234abcd");
        assertThat(response.body()).endsWith("correlation=caddy-1234abcd");
    }

    @Test
    void replacesMalformedCorrelationId() throws Exception {
        var response = send(get("/auth/otp").header(CorrelationIdFilter.HEADER, "<script>alert(1)</script>"));

        assertThat(response.headers().firstValue(CorrelationIdFilter.HEADER))
                .hasValueSatisfying(id -> assertThat(id).matches("[0-9a-f-]{36}"));
    }

    @Test
    void allowsCorsPreflightFromKnownOrigin() throws Exception {
        var response = send(get("/orders/7")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).hasValue("http://localhost:5173");
        assertThat(response.headers().firstValue("Access-Control-Allow-Credentials"))
                .hasValue("true");
    }

    @Test
    void refusesCorsPreflightFromUnknownOrigin() throws Exception {
        var response = send(get("/orders/7")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .header("Origin", "https://site-pirate.example")
                .header("Access-Control-Request-Method", "POST"));

        assertThat(response.statusCode()).isEqualTo(403);
    }
}
