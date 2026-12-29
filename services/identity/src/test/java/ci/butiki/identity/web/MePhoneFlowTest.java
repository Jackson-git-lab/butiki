package ci.butiki.identity.web;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.session.SessionService;
import ci.butiki.identity.sms.SmsSender;
import ci.butiki.identity.token.AccessTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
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

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"butiki.sms.provider=test", "butiki.mail.provider=test"})
@Import({TestcontainersConfiguration.class, MePhoneFlowTest.CapturedSms.class})
class MePhoneFlowTest {

    private static final String PHONE = "+2250712345678";
    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");

    @TestConfiguration(proxyBeanMethods = false)
    static class CapturedSms {
        static final List<String> SENT = new ArrayList<>();
        static final List<String> RECIPIENTS = new ArrayList<>();
        static final List<String> MAILS = new ArrayList<>();

        @Bean
        SmsSender capturingSmsSender() {
            return (phone, text) -> {
                RECIPIENTS.add(phone);
                SENT.add(text);
            };
        }

        @Bean
        MailSender capturingMailSender() {
            return (to, subject, text) -> MAILS.add(to + " | " + subject);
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

    @Autowired
    SessionService sessions;

    private Account account;

    @BeforeEach
    void clean() {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        CapturedSms.SENT.clear();
        CapturedSms.RECIPIENTS.clear();
        CapturedSms.MAILS.clear();
        account = accounts.save(Account.withEmail("awa@example.com"));
    }

    private HttpResponse<String> post(String path, String body, Account as) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("X-Client-Ip", "198.51.100.7")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (as != null) {
            request.header("Authorization", "Bearer " + token(as, UUID.randomUUID(), Instant.now()));
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String token(Account as, UUID sessionId, Instant authTime) {
        return accessTokens.issue(as, sessionId, Optional.empty(), authTime).value();
    }

    private HttpResponse<String> postWithToken(String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("X-Client-Ip", "198.51.100.7")
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String verification(String code) {
        return "{\"phone\":\"" + PHONE + "\",\"code\":\"" + code + "\"}";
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
    void anOldAuthenticationIsRefusedOnBothRoutes() throws Exception {
        String old = token(account, UUID.randomUUID(), Instant.now().minus(Duration.ofMinutes(11)));

        var requested = postWithToken("/me/phone", "{\"phone\":\"" + PHONE + "\"}", old);
        var verified = postWithToken("/me/phone/verify", verification("123456"), old);

        assertThat(requested.statusCode()).isEqualTo(403);
        assertThat(requested.body()).contains("\"code\":\"auth.reauthentication-required\"");
        assertThat(verified.statusCode()).isEqualTo(403);
        assertThat(verified.body()).contains("\"code\":\"auth.reauthentication-required\"");
        assertThat(CapturedSms.SENT).isEmpty();
    }

    @Test
    void aChangedNumberAlertsTheOwnerAndClosesTheOtherSessions() throws Exception {
        account.changePhone("+2250505050505");
        account = accounts.save(account);
        sessions.open(account.id(), "Autre appareil", "email");
        var current = sessions.open(account.id(), "Cet appareil", "email");
        String token = current.accessToken().value();
        postWithToken("/me/phone", "{\"phone\":\"" + PHONE + "\"}", token);
        String code = lastCode();
        CapturedSms.RECIPIENTS.clear();

        var verified = postWithToken("/me/phone/verify", verification(code), token);

        assertThat(verified.statusCode()).isEqualTo(204);
        assertThat(CapturedSms.RECIPIENTS).containsExactly("+2250505050505");
        assertThat(CapturedSms.MAILS).containsExactly("awa@example.com | Votre numéro de connexion a changé");
        assertThat(jdbc.queryForList(
                        "select user_agent from identity.sessions where revoked_reason = 'PHONE_CHANGED'",
                        String.class))
                .containsExactly("Autre appareil");
        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.sessions where revoked_at is null", Integer.class))
                .isEqualTo(1);
        assertThat(redis.keys("auth:revoked-session:*")).hasSize(1);
    }

    @Test
    void requiresASession() throws Exception {
        assertThat(post("/me/phone/verify", "{\"phone\":\"" + PHONE + "\",\"code\":\"123456\"}", null)
                        .statusCode())
                .isIn(401, 403);
    }
}
