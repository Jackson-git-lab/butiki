package ci.butiki.identity.otp;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.Csrf;
import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.mail.MailSender;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Connexion par code reçu par e-mail, par HTTP, avec Valkey et PostgreSQL réels ; les e-mails sont capturés. Les
 * règles communes avec le SMS (blocage, limites) sont couvertes par {@link OtpFlowTest}.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"butiki.sms.provider=journal", "butiki.mail.provider=test"})
@Import({TestcontainersConfiguration.class, EmailCodeFlowTest.CapturedMail.class})
class EmailCodeFlowTest {

    private static final String EMAIL = "awa.kone@example.ci";
    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");

    record Mail(String to, String subject, String text) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class CapturedMail {
        static final List<Mail> SENT = new ArrayList<>();

        @Bean
        MailSender capturingMailSender() {
            return (to, subject, text) -> SENT.add(new Mail(to, subject, text));
        }
    }

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    @Value("${local.server.port}")
    int port;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    AccountRepository accounts;

    @Autowired
    OtpHasher hasher;

    @BeforeEach
    void clean() {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        CapturedMail.SENT.clear();
    }

    private HttpResponse<String> post(String path, String body, String language) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("X-Client-Ip", "198.51.100.7")
                .header("Accept-Language", language)
                .header("Cookie", Csrf.COOKIE)
                .header(Csrf.HEADER, Csrf.TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> requestCode(String email) throws Exception {
        return post("/auth/email", "{\"email\":\"" + email + "\"}", "fr");
    }

    private HttpResponse<String> verify(String email, String code) throws Exception {
        return post("/auth/email/verify", "{\"email\":\"" + email + "\",\"code\":\"" + code + "\"}", "fr");
    }

    private String lastCode() {
        Matcher m = CODE.matcher(CapturedMail.SENT.getLast().subject());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }

    @Test
    void firstVerificationCreatesAccountWithVerifiedEmail() throws Exception {
        var sent = requestCode("  Awa.Kone@Example.CI ");

        assertThat(sent.statusCode()).isEqualTo(202);
        assertThat(body(sent).get("expiresInSeconds").asInt()).isEqualTo(300);
        assertThat(CapturedMail.SENT).singleElement().satisfies(mail -> {
            assertThat(mail.to()).isEqualTo(EMAIL);
            assertThat(mail.subject()).endsWith("est votre code Butiki");
            assertThat(mail.text()).contains(lastCode());
        });

        var signedIn = verify(EMAIL, lastCode());
        assertThat(signedIn.statusCode()).isEqualTo(200);
        assertThat(signedIn.headers().allValues("Set-Cookie"))
                .anySatisfy(c -> assertThat(c).startsWith("butiki_access="))
                .anySatisfy(c -> assertThat(c).startsWith("butiki_refresh="));
        assertThat(body(signedIn).get("newAccount").asBoolean()).isTrue();
        UUID id = UUID.fromString(body(signedIn).get("accountId").asString());
        assertThat(accounts.findById(id)).get().satisfies(a -> {
            assertThat(a.email()).hasValue(EMAIL);
            assertThat(a.isEmailVerified()).isTrue();
            assertThat(a.phone()).isEmpty();
        });
    }

    @Test
    void signsInExistingAccountFoundByEmail() throws Exception {
        Account existing = accounts.save(Account.withEmail(EMAIL));

        requestCode(EMAIL);
        var signedIn = verify(EMAIL, lastCode());

        assertThat(body(signedIn).get("newAccount").asBoolean()).isFalse();
        assertThat(body(signedIn).get("accountId").asString())
                .isEqualTo(existing.id().toString());
    }

    @Test
    void emailFollowsAcceptLanguage() throws Exception {
        post("/auth/email", "{\"email\":\"" + EMAIL + "\"}", "en");

        assertThat(CapturedMail.SENT.getLast().subject()).endsWith("is your Butiki code");
    }

    @Test
    void refusesDisposableAndMalformedAddresses() throws Exception {
        var disposable = requestCode("awa@yopmail.com");
        assertThat(disposable.statusCode()).isEqualTo(400);
        assertThat(body(disposable).get("code").asString()).isEqualTo("email.disposable");

        var malformed = requestCode("awa@");
        assertThat(malformed.statusCode()).isEqualTo(400);
        assertThat(body(malformed).get("code").asString()).isEqualTo("email.invalid");

        assertThat(CapturedMail.SENT).isEmpty();
    }

    @Test
    void codeOnlyWorksForTheAddressThatReceivedIt() throws Exception {
        requestCode(EMAIL);
        String code = lastCode();

        var other = verify("moussa@example.ci", code);
        assertThat(other.statusCode()).isEqualTo(400);
        assertThat(body(other).get("code").asString()).isEqualTo("otp.expired");
    }

    @Test
    void sameAnswerWhetherAccountExistsOrNot() throws Exception {
        accounts.save(Account.withEmail(EMAIL));

        var known = requestCode(EMAIL);
        var unknown = requestCode("moussa@example.ci");

        assertThat(known.statusCode()).isEqualTo(unknown.statusCode());
        assertThat(known.body()).isEqualTo(unknown.body());
    }

    @Test
    void neverStoresAddressInClear() throws Exception {
        requestCode(EMAIL);

        assertThat(redis.keys("otp:*")).isNotEmpty().noneMatch(k -> k.contains("awa"));
        assertThat(redis.hasKey(OtpStore.key("code", hasher.addressKey(Channel.EMAIL, EMAIL))))
                .isTrue();
    }
}
