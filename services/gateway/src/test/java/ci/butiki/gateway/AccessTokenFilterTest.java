package ci.butiki.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "butiki.gateway.access-token.issuer=" + TestTokens.ISSUER)
@Import(TestcontainersConfiguration.class)
class AccessTokenFilterTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    int port;

    @Autowired
    StringRedisTemplate redis;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("IDENTITY_URL", FakeService::url);
        registry.add("COMMERCE_URL", FakeService::url);
        registry.add("PAYMENTS_URL", FakeService::url);
        registry.add("butiki.gateway.access-token.jwk-set-uri", TestTokens::jwksUri);
    }

    @Test
    void requestWithoutTokenGoesThroughServicesDecide() throws Exception {
        assertThat(get("/shops/42", null).statusCode()).isEqualTo(200);
    }

    @Test
    void validTokenGoesThroughFromCookieOrHeader() throws Exception {
        String token = TestTokens.token(c -> c);

        assertThat(get("/shops/42", "butiki_access=" + token).statusCode()).isEqualTo(200);
        var withHeader = http.send(
                HttpRequest.newBuilder(uri("/orders/7"))
                        .header("Authorization", "Bearer " + token)
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(withHeader.statusCode()).isEqualTo(200);
    }

    @Test
    void invalidTokensStopAtTheGateway() throws Exception {
        Instant past = Instant.now().minus(Duration.ofHours(1));
        for (String token : new String[] {
            TestTokens.token(c -> c.issueTime(Date.from(past.minusSeconds(900))).expirationTime(Date.from(past))),
            TestTokens.sign(TestTokens.OTHER_KEY, TestTokens.validClaims().build()),
            TestTokens.unsigned(),
            TestTokens.token(c -> c.audience("autre-application")),
            "pas.un.jeton"
        }) {
            var response = get("/shops/42", "butiki_access=" + token);
            assertThat(response.statusCode()).as(token).isEqualTo(401);
            assertThat(response.body()).contains("\"code\":\"auth.invalid-token\"");
            assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
        }
    }

    @Test
    void closedSessionIsRefusedBeforeItsTokenExpires() throws Exception {
        String sid = UUID.randomUUID().toString();
        String token = TestTokens.token(c -> c.claim("sid", sid));
        assertThat(get("/shops/42", "butiki_access=" + token).statusCode()).isEqualTo(200);

        redis.opsForValue().set(AccessTokenFilter.REVOKED_PREFIX + sid, "1", Duration.ofMinutes(15));

        var refused = get("/shops/42", "butiki_access=" + token);
        assertThat(refused.statusCode()).isEqualTo(401);
        assertThat(refused.body()).contains("\"code\":\"auth.revoked\"");
    }

    @Test
    void tokensIssuedBeforeARightsChangeAreStale() throws Exception {
        String account = UUID.randomUUID().toString();
        Instant issued = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        String token = TestTokens.token(c -> c.subject(account).issueTime(Date.from(issued)));
        String key = AccessTokenFilter.STALE_PREFIX + account;

        for (long since : new long[] {issued.getEpochSecond() + 1, issued.getEpochSecond()}) {
            redis.opsForValue().set(key, Long.toString(since), Duration.ofMinutes(15));
            var refused = get("/shops/42", "butiki_access=" + token);
            assertThat(refused.statusCode()).isEqualTo(401);
            assertThat(refused.body()).contains("\"code\":\"auth.stale-token\"");
        }

        redis.opsForValue().set(key, Long.toString(issued.getEpochSecond() - 1), Duration.ofMinutes(15));
        assertThat(get("/shops/42", "butiki_access=" + token).statusCode()).isEqualTo(200);
    }

    @Test
    void aClosedSessionWinsOverAStaleToken() throws Exception {
        String sid = UUID.randomUUID().toString();
        String account = UUID.randomUUID().toString();
        String token = TestTokens.token(c -> c.subject(account).claim("sid", sid));
        redis.opsForValue().set(AccessTokenFilter.REVOKED_PREFIX + sid, "1", Duration.ofMinutes(15));
        redis.opsForValue()
                .set(
                        AccessTokenFilter.STALE_PREFIX + account,
                        Long.toString(Instant.now().getEpochSecond() + 5),
                        Duration.ofMinutes(15));

        assertThat(get("/shops/42", "butiki_access=" + token).body()).contains("\"code\":\"auth.revoked\"");
    }

    @Test
    void signInAndRefreshIgnoreAStaleCookie() throws Exception {
        assertThat(get("/auth/refresh", "butiki_access=perime").statusCode()).isEqualTo(200);
        assertThat(get("/webhooks/wave", "butiki_access=perime").statusCode()).isEqualTo(200);
    }

    @Test
    void everySignInPathIgnoresAStaleCookie() throws Exception {
        for (String path : new String[] {
            "/auth/csrf",
            "/auth/methods",
            "/auth/email",
            "/auth/email/verify",
            "/auth/otp",
            "/auth/otp/verify",
            "/auth/google",
            "/auth/google/callback",
            "/auth/refresh",
            "/auth/shop",
            "/auth/logout",
            "/auth/2fa/verify",
            "/auth/deletion/cancel"
        }) {
            assertThat(get(path, "butiki_access=perime").statusCode()).as(path).isEqualTo(200);
        }
    }

    @Test
    void closedSessionIsRefusedOnSecondFactorSettings() throws Exception {
        String sid = UUID.randomUUID().toString();
        String token = TestTokens.token(c -> c.claim("sid", sid));
        redis.opsForValue().set(AccessTokenFilter.REVOKED_PREFIX + sid, "1", Duration.ofMinutes(15));

        for (String path : new String[] {
            "/auth/2fa", "/auth/2fa/setup", "/auth/2fa/setup/confirm", "/auth/2fa/recovery-codes", "/auth/2fa/disable"
        }) {
            var refused = get(path, "butiki_access=" + token);
            assertThat(refused.statusCode()).as(path).isEqualTo(401);
            assertThat(refused.body()).contains("\"code\":\"auth.revoked\"");
        }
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
