package ci.butiki.notifications.sms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ci.butiki.notifications.MutableClock;
import ci.butiki.notifications.SendResult;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** L'adaptateur Orange contre un faux serveur : aucune clé réelle n'est nécessaire. */
class OrangeCiSmsSenderTest {

    private static final String TOKEN_URL = "https://orange.test/oauth/v3/token";
    private static final String SMS_URL = "https://orange.test/smsmessaging/v1/outbound/tel%3A%2B2250000/requests";
    private static final String TOKEN_JSON = "{\"token_type\":\"Bearer\",\"access_token\":\"%s\",\"expires_in\":3600}";
    private static final String SENT_JSON =
            "{\"outboundSMSMessageRequest\":{\"resourceURL\":\"https://api.orange.com/smsmessaging/v1/outbound/tel%3A%2B2250000/requests/abc-123\"}}";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));
    private final SmsMessage message = new SmsMessage("+2250712345678", "Bonjour 123", "Butiki");

    private MockRestServiceServer server;
    private OrangeCiSmsSender sender;

    @BeforeEach
    void setUp() {
        sender = build(
                CircuitBreakerConfig.ofDefaults(),
                RateLimiterConfig.custom().limitForPeriod(1000).build());
    }

    private OrangeCiSmsSender build(CircuitBreakerConfig breaker, RateLimiterConfig limiter) {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://orange.test");
        server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.build();
        return new OrangeCiSmsSender(
                client,
                new OrangeTokenClient(client, "mon-id", "mon-secret", clock),
                "+2250000",
                CircuitBreaker.of("test", breaker),
                RateLimiter.of("test", limiter));
    }

    private void expectToken(String token) {
        server.expect(once(), requestTo(TOKEN_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(
                        "Authorization", "Basic " + Base64.getEncoder().encodeToString("mon-id:mon-secret".getBytes())))
                .andExpect(content().string("grant_type=client_credentials"))
                .andRespond(withSuccess(TOKEN_JSON.formatted(token), MediaType.APPLICATION_JSON));
    }

    private void expectSms(String token, HttpStatus status) {
        var response = status.is2xxSuccessful()
                ? withStatus(status).contentType(MediaType.APPLICATION_JSON).body(SENT_JSON)
                : withStatus(status);
        server.expect(once(), requestTo(SMS_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + token))
                .andRespond(response);
    }

    @Test
    void sendsTheSmsWithTheExpectedRequest() {
        expectToken("jeton-1");
        server.expect(once(), requestTo(SMS_URL))
                .andExpect(header("Authorization", "Bearer jeton-1"))
                .andExpect(header("Content-Type", startsWith("application/json")))
                .andExpect(jsonPath("$.outboundSMSMessageRequest.address").value("tel:+2250712345678"))
                .andExpect(jsonPath("$.outboundSMSMessageRequest.senderAddress").value("tel:+2250000"))
                .andExpect(jsonPath("$.outboundSMSMessageRequest.senderName").value("Butiki"))
                .andExpect(jsonPath("$.outboundSMSMessageRequest.outboundSMSTextMessage.message")
                        .value("Bonjour 123"))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(SENT_JSON));

        SendResult result = sender.send(message);

        assertThat(result.status()).isEqualTo(SendResult.Status.SENT);
        assertThat(result.providerMessageId()).isEqualTo("abc-123");
        server.verify();
    }

    @Test
    void tokenIsCachedUntilItExpires() {
        expectToken("jeton-1");
        expectSms("jeton-1", HttpStatus.CREATED);
        expectSms("jeton-1", HttpStatus.CREATED);
        sender.send(message);
        sender.send(message);
        server.verify();
        server.reset();

        // Une heure moins une minute plus tard : le jeton est renouvelé.
        clock.advance(Duration.ofSeconds(3541));
        expectToken("jeton-2");
        expectSms("jeton-2", HttpStatus.CREATED);
        assertThat(sender.send(message).status()).isEqualTo(SendResult.Status.SENT);
        server.verify();
    }

    @Test
    void unauthorizedRefreshesTheTokenOnceAndRetries() {
        expectToken("vieux");
        expectSms("vieux", HttpStatus.UNAUTHORIZED);
        expectToken("neuf");
        expectSms("neuf", HttpStatus.CREATED);

        assertThat(sender.send(message).status()).isEqualTo(SendResult.Status.SENT);
        server.verify();
    }

    @Test
    void secondUnauthorizedIsTransient() {
        expectToken("a");
        expectSms("a", HttpStatus.UNAUTHORIZED);
        expectToken("b");
        expectSms("b", HttpStatus.UNAUTHORIZED);

        SendResult result = sender.send(message);

        assertThat(result.status()).isEqualTo(SendResult.Status.TRANSIENT);
        assertThat(result.error()).isEqualTo("http-401");
        server.verify();
    }

    @Test
    void serverErrorsAndThrottlingAreTransient() {
        for (HttpStatus status :
                new HttpStatus[] {HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.TOO_MANY_REQUESTS, HttpStatus.FORBIDDEN}) {
            var local = build(
                    CircuitBreakerConfig.ofDefaults(),
                    RateLimiterConfig.custom().limitForPeriod(1000).build());
            expectToken("t");
            expectSms("t", status);

            SendResult result = local.send(message);

            assertThat(result.status()).as(status.toString()).isEqualTo(SendResult.Status.TRANSIENT);
            assertThat(result.counted()).isTrue();
            assertThat(result.error()).isEqualTo("http-" + status.value());
        }
    }

    @Test
    void clientErrorIsPermanent() {
        expectToken("t");
        expectSms("t", HttpStatus.BAD_REQUEST);

        SendResult result = sender.send(message);

        assertThat(result.status()).isEqualTo(SendResult.Status.PERMANENT);
        assertThat(result.error()).isEqualTo("http-400");
    }

    @Test
    void tokenFailureIsTransient() {
        server.expect(once(), requestTo(TOKEN_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        SendResult result = sender.send(message);

        assertThat(result.status()).isEqualTo(SendResult.Status.TRANSIENT);
        assertThat(result.error()).isEqualTo("oauth-failed");
    }

    @Test
    void openCircuitSendsNothingAndDoesNotCountTheAttempt() {
        var strict = CircuitBreakerConfig.custom()
                .slidingWindowSize(2)
                .minimumNumberOfCalls(2)
                .failureRateThreshold(50)
                .build();
        sender = build(strict, RateLimiterConfig.custom().limitForPeriod(1000).build());
        expectToken("t");
        expectSms("t", HttpStatus.SERVICE_UNAVAILABLE);
        expectSms("t", HttpStatus.SERVICE_UNAVAILABLE);
        sender.send(message);
        sender.send(message);

        SendResult result = sender.send(message);

        assertThat(result.status()).isEqualTo(SendResult.Status.TRANSIENT);
        assertThat(result.counted()).isFalse();
        assertThat(result.error()).isEqualTo("circuit-open");
        server.verify();
    }

    @Test
    void rateLimitRefusesWithoutSending() {
        var oneAtATime = RateLimiterConfig.custom()
                .limitForPeriod(1)
                .limitRefreshPeriod(Duration.ofMinutes(1))
                .timeoutDuration(Duration.ZERO)
                .build();
        sender = build(CircuitBreakerConfig.ofDefaults(), oneAtATime);
        expectToken("t");
        expectSms("t", HttpStatus.CREATED);
        sender.send(message);

        SendResult result = sender.send(message);

        assertThat(result.counted()).isFalse();
        assertThat(result.error()).isEqualTo("rate-limited");
        server.verify();
    }
}
