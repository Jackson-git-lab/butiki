package ci.butiki.identity.web;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.token.AccessTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class MeConsentsTest {

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @Value("${local.server.port}")
    int port;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    AccountRepository accounts;

    @Autowired
    AccessTokens accessTokens;

    private Account account;

    @BeforeEach
    void clean() {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        account = accounts.save(Account.withEmail("awa@example.com"));
    }

    private HttpResponse<String> call(String method, String body, Account as) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/me/consents"))
                .header("Content-Type", "application/json")
                .header("X-Client-Ip", "198.51.100.7")
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (as != null) {
            String token = accessTokens
                    .issue(as, UUID.randomUUID(), Optional.empty(), Instant.now())
                    .value();
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void nothingIsConsentedByDefault() throws Exception {
        var response = call("GET", null, account);

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode body = json.readTree(response.body());
        assertThat(body.get("sms").get("granted").asBoolean()).isFalse();
        assertThat(body.get("email").get("granted").asBoolean()).isFalse();
        assertThat(body.get("sms").path("changedAt").isNull()
                        || body.get("sms").path("changedAt").isMissingNode())
                .isTrue();
    }

    @Test
    void eachChannelIsGrantedAndRevokedOnItsOwn() throws Exception {
        var granted = call("PUT", "{\"sms\":true}", account);
        assertThat(granted.statusCode()).isEqualTo(200);
        JsonNode state = json.readTree(granted.body());
        assertThat(state.get("sms").get("granted").asBoolean()).isTrue();
        assertThat(state.get("sms").get("changedAt").asString()).isNotBlank();
        assertThat(state.get("email").get("granted").asBoolean()).isFalse();

        var both = json.readTree(call("PUT", "{\"email\":true}", account).body());
        assertThat(both.get("sms").get("granted").asBoolean()).isTrue();
        assertThat(both.get("email").get("granted").asBoolean()).isTrue();

        var revoked = json.readTree(call("PUT", "{\"sms\":false}", account).body());
        assertThat(revoked.get("sms").get("granted").asBoolean()).isFalse();
        assertThat(revoked.get("email").get("granted").asBoolean()).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from identity.account_consents", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void aRequestWithoutChannelIsRefusedAndAnonymousCallersAreUnauthorized() throws Exception {
        assertThat(call("PUT", "{}", account).statusCode()).isEqualTo(400);
        assertThat(call("GET", null, null).statusCode()).isEqualTo(401);
    }

    @Test
    void consentsDisappearWithTheAccount() throws Exception {
        call("PUT", "{\"sms\":true,\"email\":true}", account);

        jdbc.update("delete from identity.accounts where id = ?", account.id());

        assertThat(jdbc.queryForObject("select count(*) from identity.account_consents", Integer.class))
                .isZero();
    }
}
