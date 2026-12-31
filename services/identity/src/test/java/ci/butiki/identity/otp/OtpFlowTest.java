package ci.butiki.identity.otp;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.Csrf;
import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.sms.SmsSender;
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

/** Parcours complet par HTTP, avec Valkey et PostgreSQL réels ; les SMS sont capturés au lieu d'être envoyés. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.sms.provider=test",
            "butiki.otp.max-sends-per-address=3",
            "butiki.otp.max-sends-per-ip=4",
            "butiki.otp.max-attempts-per-address=8",
            "butiki.otp.max-verifications-per-ip=8"
        })
@Import({TestcontainersConfiguration.class, OtpFlowTest.CapturedSms.class})
class OtpFlowTest {

    private static final String PHONE = "+2250712345678";
    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");

    record Sms(String phone, String text) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class CapturedSms {
        static final List<Sms> SENT = new ArrayList<>();

        @Bean
        SmsSender capturingSmsSender() {
            return (phone, text) -> SENT.add(new Sms(phone, text));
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

    /** Adresse IP propre à chaque test : les compteurs par adresse ne se mélangent pas. */
    private String ip;

    @BeforeEach
    void clean() {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        CapturedSms.SENT.clear();
        ip = "198.51.100." + (int) (Math.random() * 250 + 1);
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return post(path, body, null);
    }

    private HttpResponse<String> post(String path, String body, String language) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("X-Client-Ip", ip)
                .header("Cookie", Csrf.COOKIE)
                .header(Csrf.HEADER, Csrf.TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (language != null) {
            request.header("Accept-Language", language);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> requestCode(String phone) throws Exception {
        return post("/auth/otp", "{\"phone\":\"" + phone + "\"}");
    }

    private HttpResponse<String> verify(String phone, String code) throws Exception {
        return post("/auth/otp/verify", "{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}");
    }

    private String lastCode() {
        Matcher m = CODE.matcher(CapturedSms.SENT.getLast().text());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private static String wrong(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }

    @Test
    void firstVerificationCreatesAccountThenSignsIn() throws Exception {
        var sent = requestCode("07 12 34 56 78");

        assertThat(sent.statusCode()).isEqualTo(202);
        assertThat(body(sent).get("expiresInSeconds").asInt()).isEqualTo(300);
        assertThat(CapturedSms.SENT).singleElement().satisfies(sms -> {
            assertThat(sms.phone()).isEqualTo(PHONE);
            assertThat(sms.text()).startsWith("Butiki : votre code est ");
        });

        var signedIn = verify(PHONE, lastCode());
        assertThat(signedIn.statusCode()).isEqualTo(200);
        assertThat(body(signedIn).get("newAccount").asBoolean()).isTrue();
        UUID id = UUID.fromString(body(signedIn).get("accountId").asString());
        assertThat(accounts.findById(id))
                .get()
                .satisfies(a -> assertThat(a.isPhoneVerified()).isTrue());

        redis.delete(OtpStore.key("resend", phoneKey()));
        requestCode(PHONE);
        var again = verify(PHONE, lastCode());
        assertThat(body(again).get("newAccount").asBoolean()).isFalse();
        assertThat(body(again).get("accountId").asString()).isEqualTo(id.toString());
    }

    @Test
    void smsFollowsAcceptLanguageFrenchByDefault() throws Exception {
        post("/auth/otp", "{\"phone\":\"0501020304\"}", "en-GB,en;q=0.9");
        assertThat(CapturedSms.SENT.getLast().text()).startsWith("Butiki: your code is ");

        post("/auth/otp", "{\"phone\":\"0102030405\"}", "es");
        assertThat(CapturedSms.SENT.getLast().text()).startsWith("Butiki : votre code est ");
    }

    @Test
    void codeIsSingleUse() throws Exception {
        requestCode(PHONE);
        String code = lastCode();

        assertThat(verify(PHONE, code).statusCode()).isEqualTo(200);
        var reused = verify(PHONE, code);
        assertThat(reused.statusCode()).isEqualTo(400);
        assertThat(body(reused).get("code").asString()).isEqualTo("otp.expired");
    }

    @Test
    void wrongCodeTellsRemainingAttemptsThenLocks() throws Exception {
        requestCode(PHONE);
        String code = lastCode();

        var first = verify(PHONE, wrong(code));
        assertThat(first.statusCode()).isEqualTo(400);
        assertThat(first.headers().firstValue("Content-Type"))
                .hasValueSatisfying(t -> assertThat(t).startsWith("application/problem+json"));
        assertThat(body(first).get("code").asString()).isEqualTo("otp.invalid");
        assertThat(body(first).get("remainingAttempts").asInt()).isEqualTo(4);

        for (int i = 0; i < 3; i++) {
            verify(PHONE, wrong(code));
        }
        var locked = verify(PHONE, wrong(code));
        assertThat(locked.statusCode()).isEqualTo(429);
        assertThat(body(locked).get("code").asString()).isEqualTo("otp.locked");
        assertThat(locked.headers().firstValue("Retry-After")).hasValue("900");

        assertThat(verify(PHONE, code).statusCode())
                .as("le bon code ne passe plus")
                .isEqualTo(429);
        assertThat(requestCode(PHONE).statusCode()).as("ni un nouvel envoi").isEqualTo(429);
    }

    @Test
    void eachNewLockLastsTwiceAsLong() throws Exception {
        for (long expected : new long[] {900, 1800, 3600}) {
            redis.delete(List.of(
                    OtpStore.key("lock", guesserKey()),
                    OtpStore.key("attempts", phoneKey()),
                    OtpStore.key("verifications", "ip:" + ip),
                    OtpStore.key("resend", phoneKey())));
            requestCode(PHONE);
            String code = lastCode();
            HttpResponse<String> response = null;
            for (int i = 0; i < 5; i++) {
                response = verify(PHONE, wrong(code));
            }
            assertThat(response.statusCode()).isEqualTo(429);
            assertThat(response.headers().firstValue("Retry-After")).hasValue(Long.toString(expected));
        }
    }

    @Test
    void wrongCodesFromOneIpDoNotLockTheOwnerOut() throws Exception {
        requestCode(PHONE);
        String code = lastCode();
        for (int i = 0; i < 5; i++) {
            verify(PHONE, wrong(code));
        }
        assertThat(verify(PHONE, code).statusCode()).isEqualTo(429);

        ip = "192.0.2.10";
        assertThat(verify(PHONE, code).statusCode()).isEqualTo(200);
    }

    @Test
    void wrongCodesSpreadOverSeveralIpsLockTheNumber() throws Exception {
        requestCode(PHONE);
        String code = lastCode();
        HttpResponse<String> response = null;
        for (int i = 0; i < 8; i++) {
            ip = "192.0.2." + (20 + i / 4);
            response = verify(PHONE, wrong(code));
        }
        assertThat(body(response).get("code").asString()).isEqualTo("otp.locked");

        ip = "192.0.2.30";
        assertThat(verify(PHONE, code).statusCode()).isEqualTo(429);
        redis.delete(OtpStore.key("resend", phoneKey()));
        assertThat(requestCode(PHONE).statusCode()).isEqualTo(429);
    }

    @Test
    void attemptsAreCountedBeforeTheCodeIsCompared() throws Exception {
        requestCode(PHONE);
        String code = lastCode();
        // Cinq essais déjà en cours de traitement : le suivant ne doit pas être comparé, même avec le bon code.
        redis.opsForValue().set(OtpStore.key("attempts", guesserKey()), "5");

        var refused = verify(PHONE, code);

        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(body(refused).get("code").asString()).isEqualTo("otp.locked");
    }

    @Test
    void resendNeedsToWait() throws Exception {
        assertThat(requestCode(PHONE).statusCode()).isEqualTo(202);

        var tooSoon = requestCode(PHONE);
        assertThat(tooSoon.statusCode()).isEqualTo(429);
        assertThat(body(tooSoon).get("code").asString()).isEqualTo("otp.resend-too-soon");
        assertThat(Integer.parseInt(tooSoon.headers().firstValue("Retry-After").orElseThrow()))
                .isBetween(1, 60);
        assertThat(CapturedSms.SENT).hasSize(1);
    }

    @Test
    void limitsSendsPerPhone() throws Exception {
        for (int i = 0; i < 3; i++) {
            redis.delete(OtpStore.key("resend", phoneKey()));
            ip = "203.0.113." + (i + 1);
            assertThat(requestCode(PHONE).statusCode()).isEqualTo(202);
        }
        redis.delete(OtpStore.key("resend", phoneKey()));
        ip = "203.0.113.99";

        var refused = requestCode(PHONE);
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(body(refused).get("code").asString()).isEqualTo("otp.too-many");
    }

    @Test
    void limitsSendsPerIp() throws Exception {
        for (int i = 0; i < 4; i++) {
            assertThat(requestCode("+22507000000" + (10 + i)).statusCode()).isEqualTo(202);
        }
        var refused = requestCode("+2250700000099");
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(body(refused).get("code").asString()).isEqualTo("otp.too-many");
        assertThat(CapturedSms.SENT).hasSize(4);
    }

    @Test
    void sameAnswerWhetherAccountExistsOrNot() throws Exception {
        accounts.save(Account.withPhone("0501020304"));

        var known = requestCode("0501020304");
        var unknown = requestCode("0102030405");

        assertThat(known.statusCode()).isEqualTo(unknown.statusCode());
        assertThat(known.body()).isEqualTo(unknown.body());
    }

    @Test
    void suspendedAccountCannotSignIn() throws Exception {
        Account account = Account.withPhone(PHONE);
        account.suspend();
        accounts.save(account);
        requestCode(PHONE);

        var refused = verify(PHONE, lastCode());
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(body(refused).get("code").asString()).isEqualTo("account.suspended");
    }

    @Test
    void rejectsMalformedInput() throws Exception {
        var badPhone = requestCode("12345");
        assertThat(badPhone.statusCode()).isEqualTo(400);
        assertThat(body(badPhone).get("code").asString()).isEqualTo("phone.invalid");

        assertThat(verify(PHONE, "12ab56").statusCode()).isEqualTo(400);
        assertThat(post("/auth/otp", "{}").statusCode()).isEqualTo(400);
    }

    @Test
    void neverStoresPhoneOrCodeInClear() throws Exception {
        requestCode(PHONE);
        String code = lastCode();

        var keys = redis.keys("otp:*");
        assertThat(keys).isNotEmpty().noneMatch(k -> k.contains("0712345678"));
        for (String key : keys) {
            assertThat(redis.opsForValue().get(key)).doesNotContain(code).doesNotContain("0712345678");
        }
        assertThat(redis.getExpire(OtpStore.key("code", phoneKey()))).isBetween(1L, 300L);
    }

    private String guesserKey() {
        return OtpService.guesserKey(phoneKey(), ip);
    }

    private String phoneKey() {
        return hasher.addressKey(Channel.SMS, PHONE);
    }
}
