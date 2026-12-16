package ci.butiki.identity.web;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.sms.SmsSender;
import ci.butiki.identity.token.AccessTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "butiki.sms.provider=test")
@Import({TestcontainersConfiguration.class, MePhoneFlowTest.CapturedSms.class})
class MePhoneFlowTest {

    private static final String PHONE = "+2250712345678";
    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");

    @TestConfiguration(proxyBeanMethods = false)
    static class CapturedSms {
        static final List<String> SENT = new ArrayList<>();

        @Bean
        SmsSender capturingSmsSender() {
            return (phone, text) -> SENT.add(text);
        }
    }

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
    AccessTokens accessTokens;

    private Account account;

    @BeforeEach
    void clean() {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        CapturedSms.SENT.clear();
        account = accounts.save(Account.withEmail("awa@example.com"));
    }

    private HttpResponse<String> post(String path, String body, Account as) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("X-Client-Ip", "198.51.100.7")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (as != null) {
            String token = accessTokens
                    .issue(as, UUID.randomUUID(), Optional.empty(), Instant.now())
                    .value();
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String lastCode() {
        Matcher m = CODE.matcher(CapturedSms.SENT.getLast());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    @Test
    void verifiedNumberIsAddedToTheAccount() throws Exception {
        assertThat(post("/me/phone", "{\"phone\":\"07 12 34 56 78\"}", account).statusCode())
                .isEqualTo(202);

        var verified =
                post("/me/phone/verify", "{\"phone\":\"" + PHONE + "\",\"code\":\"" + lastCode() + "\"}", account);

        assertThat(verified.statusCode()).isEqualTo(204);
        assertThat(accounts.findById(account.id())).get().satisfies(a -> {
            assertThat(a.phone()).hasValue(PHONE);
            assertThat(a.isPhoneVerified()).isTrue();
        });
    }

    @Test
    void numberOfAnotherAccountIsRefusedAfterTheCode() throws Exception {
        accounts.save(Account.withPhone(PHONE));
        post("/me/phone", "{\"phone\":\"" + PHONE + "\"}", account);

        var verified =
                post("/me/phone/verify", "{\"phone\":\"" + PHONE + "\",\"code\":\"" + lastCode() + "\"}", account);

        assertThat(verified.statusCode()).isEqualTo(409);
        assertThat(verified.body()).contains("\"code\":\"phone.taken\"");
        assertThat(accounts.findById(account.id()))
                .get()
                .satisfies(a -> assertThat(a.phone()).isEmpty());
    }

    @Test
    void requiresASession() throws Exception {
        assertThat(post("/me/phone/verify", "{\"phone\":\"" + PHONE + "\",\"code\":\"123456\"}", null)
                        .statusCode())
                .isIn(401, 403);
    }
}
