package ci.butiki.identity.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.identity.Csrf;
import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.token.AccessTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Activation, renouvellement des codes de secours et désactivation de la validation en deux étapes, par HTTP, avec
 * PostgreSQL et Valkey réels ; les e-mails sont capturés.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"butiki.sms.provider=journal", "butiki.mail.provider=test"})
@Import({TestcontainersConfiguration.class, MfaFlowTest.CapturedMail.class})
class MfaFlowTest {

    record Mail(String to, String subject, String text) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class CapturedMail {
        static final List<Mail> SENT = Collections.synchronizedList(new ArrayList<>());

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
    AccessTokens accessTokens;

    @Autowired
    MfaStore store;

    @Autowired
    SecretCipher cipher;

    private Account account;

    @BeforeEach
    void clean() {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        CapturedMail.SENT.clear();
        account = accounts.save(Account.withEmail("awa@example.com"));
    }

    private String token(Account as, Instant authTime) {
        return accessTokens
                .issue(as, UUID.randomUUID(), Optional.empty(), authTime, List.of("email", "otp", "mfa"), false)
                .value();
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("X-Client-Ip", "198.51.100.7")
                .header("User-Agent", "test-navigateur");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        request.method(
                method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return send("POST", path, body, token(account, Instant.now()));
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }

    /** Code que afficherait l'application pour ce secret, au pas courant plus {@code offset}. */
    private static String codeFor(String secret, int offset) {
        return Totp.code(Base32.decode(secret), Totp.stepAt(Instant.now()) + offset);
    }

    private String startSetup() throws Exception {
        var response = post("/auth/2fa/setup", null);
        assertThat(response.statusCode()).isEqualTo(200);
        return body(response).get("secret").asString();
    }

    /** Active la validation ; renvoie le secret et les codes de secours. */
    private record Enabled(String secret, String usedCode, List<String> recoveryCodes) {}

    private Enabled enable() throws Exception {
        String secret = startSetup();
        String used = codeFor(secret, 0);
        var confirmed = post("/auth/2fa/setup/confirm", "{\"code\":\"" + used + "\"}");
        assertThat(confirmed.statusCode()).isEqualTo(200);
        List<String> codes = new ArrayList<>();
        body(confirmed).get("recoveryCodes").forEach(c -> codes.add(c.asString()));
        return new Enabled(secret, used, codes);
    }

    private List<String> events() {
        return jdbc.queryForList(
                "select type from identity.security_events where account_id = ? order by created_at, id",
                String.class,
                account.id());
    }

    @Test
    void activationGivesSecretThenTenRecoveryCodes() throws Exception {
        var setup = post("/auth/2fa/setup", null);

        assertThat(setup.statusCode()).isEqualTo(200);
        assertThat(setup.headers().firstValue("Cache-Control"))
                .hasValueSatisfying(c -> assertThat(c).contains("no-store"));
        JsonNode started = body(setup);
        String secret = started.get("secret").asString();
        assertThat(Base32.decode(secret)).hasSize(20);
        assertThat(started.get("otpauthUri").asString())
                .startsWith("otpauth://totp/Butiki:awa%40example.com?secret=" + secret);
        assertThat(started.get("expiresInSeconds").asInt()).isEqualTo(600);
        assertThat(body(send("GET", "/auth/2fa", null, token(account, Instant.now())))
                        .get("enabled")
                        .asBoolean())
                .isFalse();

        var confirmed = post("/auth/2fa/setup/confirm", "{\"code\":\"" + codeFor(secret, 0) + "\"}");

        assertThat(confirmed.statusCode()).isEqualTo(200);
        assertThat(confirmed.headers().firstValue("Cache-Control"))
                .hasValueSatisfying(c -> assertThat(c).contains("no-store"));
        JsonNode codes = body(confirmed).get("recoveryCodes");
        assertThat(codes).hasSize(10);
        codes.forEach(c -> assertThat(c.asString()).matches("[A-HJ-NP-Z2-7]{5}-[A-HJ-NP-Z2-7]{5}"));

        var status = body(send("GET", "/auth/2fa", null, token(account, Instant.now())));
        assertThat(status.get("enabled").asBoolean()).isTrue();
        assertThat(status.get("confirmedAt").asString()).isNotBlank();
        assertThat(status.get("recoveryCodesRemaining").asInt()).isEqualTo(10);

        assertThat(events()).containsExactly("MFA_ENABLED");
        assertThat(CapturedMail.SENT).singleElement().satisfies(mail -> {
            assertThat(mail.to()).isEqualTo("awa@example.com");
            assertThat(mail.subject()).contains("activée");
            assertThat(mail.text()).doesNotContain(secret);
        });
    }

    @Test
    void secretIsStoredEncryptedNotInTheClear() throws Exception {
        String secret = startSetup();

        byte[] stored = jdbc.queryForObject(
                "select secret_ciphertext from identity.totp_credentials where account_id = ?",
                byte[].class,
                account.id());
        assertThat(stored).hasSize(48).isNotEqualTo(Base32.decode(secret));
        assertThat(cipher.decrypt(new SecretCipher.Sealed(stored, 1), account.id()))
                .isEqualTo(Base32.decode(secret));
        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.recovery_codes where account_id = ?",
                        Integer.class,
                        account.id()))
                .isZero();
    }

    @Test
    void secondSetupReplacesAnUnconfirmedSecretButNeverAConfirmedOne() throws Exception {
        String first = startSetup();
        String second = startSetup();
        assertThat(second).isNotEqualTo(first);

        var oldCode = post("/auth/2fa/setup/confirm", "{\"code\":\"" + codeFor(first, 0) + "\"}");
        assertThat(oldCode.statusCode()).isEqualTo(400);

        var confirmed = post("/auth/2fa/setup/confirm", "{\"code\":\"" + codeFor(second, 0) + "\"}");
        assertThat(confirmed.statusCode()).isEqualTo(200);

        var again = post("/auth/2fa/setup", null);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(again.body()).contains("\"code\":\"mfa.already-enabled\"");
    }

    @Test
    void loginOlderThanTenMinutesIsRefused() throws Exception {
        String old = token(account, Instant.now().minusSeconds(11 * 60));

        for (String path : List.of(
                "/auth/2fa/setup", "/auth/2fa/setup/confirm", "/auth/2fa/recovery-codes", "/auth/2fa/disable")) {
            var response = send("POST", path, "{\"code\":\"123456\"}", old);
            assertThat(response.statusCode()).as(path).isEqualTo(403);
            assertThat(response.body()).as(path).contains("\"code\":\"auth.reauthentication-required\"");
        }
        // La lecture de l'état reste possible : l'écran de réglages doit pouvoir s'afficher.
        assertThat(send("GET", "/auth/2fa", null, old).statusCode()).isEqualTo(200);
        assertThat(jdbc.queryForObject("select count(*) from identity.totp_credentials", Integer.class))
                .isZero();
    }

    @Test
    void anonymousCallsAreRefused() throws Exception {
        assertThat(send("GET", "/auth/2fa", null, null).statusCode()).isEqualTo(401);
        assertThat(send("POST", "/auth/2fa/setup", null, null).statusCode()).isEqualTo(401);
    }

    @Test
    void cookieSessionNeedsTheCsrfToken() throws Exception {
        String access = token(account, Instant.now());
        var withoutCsrf = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/auth/2fa/setup"))
                .header("Cookie", "butiki_access=" + access)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        var refused = http.send(withoutCsrf, HttpResponse.BodyHandlers.ofString());
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("\"code\":\"auth.csrf\"");

        var withCsrf = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/auth/2fa/setup"))
                .header("Cookie", Csrf.cookies("butiki_access=" + access))
                .header(Csrf.HEADER, Csrf.TOKEN)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        assertThat(http.send(withCsrf, HttpResponse.BodyHandlers.ofString()).statusCode())
                .isEqualTo(200);
    }

    @Test
    void confirmationWithoutSetupOrAfterExpiryIsRefused() throws Exception {
        var none = post("/auth/2fa/setup/confirm", "{\"code\":\"123456\"}");
        assertThat(none.statusCode()).isEqualTo(409);
        assertThat(none.body()).contains("\"code\":\"mfa.setup-expired\"");

        String secret = startSetup();
        jdbc.update(
                "update identity.totp_credentials set setup_expires_at = now() - interval '1 minute' where account_id = ?",
                account.id());

        var expired = post("/auth/2fa/setup/confirm", "{\"code\":\"" + codeFor(secret, 0) + "\"}");
        assertThat(expired.statusCode()).isEqualTo(409);
        assertThat(expired.body()).contains("\"code\":\"mfa.setup-expired\"");
        assertThat(events()).doesNotContain("MFA_ENABLED");
    }

    @Test
    void wrongCodesCountDownThenLockTheAccount() throws Exception {
        startSetup();

        for (int remaining = 4; remaining >= 1; remaining--) {
            var wrong = post("/auth/2fa/setup/confirm", "{\"code\":\"000000\"}");
            assertThat(wrong.statusCode()).isEqualTo(400);
            assertThat(wrong.body()).contains("\"code\":\"mfa.invalid-code\"");
            assertThat(body(wrong).get("remainingAttempts").asInt()).isEqualTo(remaining);
        }
        var locked = post("/auth/2fa/setup/confirm", "{\"code\":\"000000\"}");

        assertThat(locked.statusCode()).isEqualTo(429);
        assertThat(locked.body()).contains("\"code\":\"mfa.locked\"");
        assertThat(locked.headers().firstValue("Retry-After")).hasValue("900");
        // Le blocage répond avant tout calcul de code.
        assertThat(post("/auth/2fa/setup/confirm", "{\"code\":\"000000\"}").statusCode())
                .isEqualTo(429);
        assertThat(events())
                .containsExactly("MFA_FAILED", "MFA_FAILED", "MFA_FAILED", "MFA_FAILED", "MFA_FAILED", "MFA_LOCKED");
        assertThat(CapturedMail.SENT)
                .singleElement()
                .satisfies(mail -> assertThat(mail.subject()).contains("Trop de codes"));
    }

    @Test
    void lockDoublesAtEachNewLock() throws Exception {
        startSetup();
        for (int i = 0; i < 5; i++) {
            post("/auth/2fa/setup/confirm", "{\"code\":\"000000\"}");
        }
        redis.delete(Lockouts.key("lock", account.id()));

        HttpResponse<String> second = null;
        for (int i = 0; i < 5; i++) {
            second = post("/auth/2fa/setup/confirm", "{\"code\":\"000000\"}");
        }

        assertThat(second.statusCode()).isEqualTo(429);
        assertThat(second.headers().firstValue("Retry-After")).hasValue("1800");
    }

    @Test
    void recoveryAndTotpCodesShareTheSameAttempts() throws Exception {
        enable();
        for (int i = 0; i < 2; i++) {
            post("/auth/2fa/disable", "{\"recoveryCode\":\"AAAAA-AAAAA\"}");
            post("/auth/2fa/disable", "{\"code\":\"000000\"}");
        }
        var fifth = post("/auth/2fa/disable", "{\"code\":\"000000\"}");

        assertThat(fifth.statusCode()).isEqualTo(429);
        assertThat(fifth.body()).contains("\"code\":\"mfa.locked\"");
    }

    @Test
    void concurrentDoubleConfirmationActivatesOnce() throws Exception {
        String secret = startSetup();
        String code = codeFor(secret, 0);
        String token = token(account, Instant.now());
        var go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<HttpResponse<String>>> calls = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                calls.add(pool.submit(() -> {
                    go.await();
                    return send("POST", "/auth/2fa/setup/confirm", "{\"code\":\"" + code + "\"}", token);
                }));
            }
            go.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (var call : calls) {
                statuses.add(call.get().statusCode());
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        }

        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.recovery_codes where account_id = ?",
                        Integer.class,
                        account.id()))
                .isEqualTo(10);
        assertThat(events()).containsExactly("MFA_ENABLED");
        assertThat(CapturedMail.SENT).hasSize(1);
    }

    @Test
    void replayedCodeIsRefusedAndCountsAsAnAttempt() throws Exception {
        Enabled enabled = enable();
        // Le code de l'activation a déjà servi : il ne désactive pas.
        var replay = post("/auth/2fa/disable", "{\"code\":\"" + enabled.usedCode() + "\"}");

        assertThat(replay.statusCode()).isEqualTo(400);
        assertThat(replay.body()).contains("\"code\":\"mfa.invalid-code\"");
        assertThat(body(replay).get("remainingAttempts").asInt()).isEqualTo(4);
        assertThat(store.find(account.id())).isPresent();
        assertThat(events()).containsExactly("MFA_ENABLED", "MFA_FAILED");
    }

    @Test
    void sameStepCannotBeUsedTwiceAtTheSameTime() throws Exception {
        Enabled enabled = enable();
        // Pas suivant : jamais utilisé, accepté par la fenêtre de ±1.
        String code = codeFor(enabled.secret(), 1);
        String token = token(account, Instant.now());
        var go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<HttpResponse<String>>> calls = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                calls.add(pool.submit(() -> {
                    go.await();
                    return send("POST", "/auth/2fa/recovery-codes", "{\"code\":\"" + code + "\"}", token);
                }));
            }
            go.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (var call : calls) {
                statuses.add(call.get().statusCode());
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 400);
        }
    }

    @Test
    void disablingWithAnAppCodeRemovesEverything() throws Exception {
        Enabled enabled = enable();

        var disabled = post("/auth/2fa/disable", "{\"code\":\"" + codeFor(enabled.secret(), 1) + "\"}");

        assertThat(disabled.statusCode()).isEqualTo(204);
        assertThat(store.find(account.id())).isEmpty();
        assertThat(store.remainingRecoveryCodes(account.id())).isZero();
        assertThat(body(send("GET", "/auth/2fa", null, token(account, Instant.now())))
                        .get("enabled")
                        .asBoolean())
                .isFalse();
        assertThat(events()).containsExactly("MFA_ENABLED", "MFA_DISABLED");
        assertThat(CapturedMail.SENT).extracting(Mail::subject).anyMatch(s -> s.contains("désactivée"));
    }

    @Test
    void disablingWithARecoveryCodeUsesItUpAndWarns() throws Exception {
        Enabled enabled = enable();
        String typed = enabled.recoveryCodes().getFirst().replace("-", "").toLowerCase();

        var disabled = post("/auth/2fa/disable", "{\"recoveryCode\":\"" + typed + "\"}");

        assertThat(disabled.statusCode()).isEqualTo(204);
        assertThat(events()).containsExactly("MFA_ENABLED", "RECOVERY_CODE_USED", "MFA_DISABLED");
        assertThat(CapturedMail.SENT).extracting(Mail::subject).anyMatch(s -> s.contains("code de secours"));
        // Rien ne reste : le code utilisé non plus, et on peut recommencer l'activation.
        assertThat(startSetup()).isNotBlank();
    }

    @Test
    void aRecoveryCodeWorksOnlyOnce() {
        UUID id = account.id();
        byte[] hash = new byte[32];
        hash[0] = 7;
        jdbc.update("insert into identity.recovery_codes (account_id, code_hash) values (?, ?)", id, hash);

        assertThat(store.consumeRecoveryCode(id, hash)).isTrue();
        assertThat(store.consumeRecoveryCode(id, hash)).isFalse();
        assertThat(store.remainingRecoveryCodes(id)).isZero();
    }

    @Test
    void disableNeedsExactlyOneProofAndDoesNotCountWithoutIt() throws Exception {
        Enabled enabled = enable();

        var none = post("/auth/2fa/disable", "{}");
        var both = post(
                "/auth/2fa/disable",
                "{\"code\":\"" + codeFor(enabled.secret(), 1) + "\",\"recoveryCode\":\""
                        + enabled.recoveryCodes().getFirst() + "\"}");

        assertThat(none.statusCode()).isEqualTo(400);
        assertThat(both.statusCode()).isEqualTo(400);
        assertThat(events()).containsExactly("MFA_ENABLED");
        assertThat(store.find(account.id())).isPresent();
    }

    @Test
    void disableAndRegenerateNeedActiveValidation() throws Exception {
        var disable = post("/auth/2fa/disable", "{\"code\":\"123456\"}");
        var regenerate = post("/auth/2fa/recovery-codes", "{\"code\":\"123456\"}");

        assertThat(disable.statusCode()).isEqualTo(409);
        assertThat(disable.body()).contains("\"code\":\"mfa.not-enabled\"");
        assertThat(regenerate.statusCode()).isEqualTo(409);
    }

    @Test
    void regeneratedCodesReplaceTheOldOnesInOneGo() throws Exception {
        Enabled enabled = enable();
        String oldCode = enabled.recoveryCodes().getFirst();

        var regenerated = post("/auth/2fa/recovery-codes", "{\"code\":\"" + codeFor(enabled.secret(), 1) + "\"}");

        assertThat(regenerated.statusCode()).isEqualTo(200);
        assertThat(regenerated.headers().firstValue("Cache-Control"))
                .hasValueSatisfying(c -> assertThat(c).contains("no-store"));
        List<String> fresh = new ArrayList<>();
        body(regenerated).get("recoveryCodes").forEach(c -> fresh.add(c.asString()));
        assertThat(fresh).hasSize(10).doesNotContainAnyElementsOf(enabled.recoveryCodes());
        assertThat(store.remainingRecoveryCodes(account.id())).isEqualTo(10);
        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.recovery_codes where account_id = ?",
                        Integer.class,
                        account.id()))
                .isEqualTo(10);

        var old = post("/auth/2fa/disable", "{\"recoveryCode\":\"" + oldCode + "\"}");
        assertThat(old.statusCode()).isEqualTo(400);
        assertThat(events()).containsExactly("MFA_ENABLED", "RECOVERY_CODES_REGENERATED", "MFA_FAILED");
    }

    @Test
    void securityEventsAreAppendOnlyAndKeepOnlyAHashOfTheAddress() throws Exception {
        enable();

        Map<String, Object> row = jdbc.queryForMap(
                "select id, ip_hash, user_agent, session_id from identity.security_events where account_id = ?",
                account.id());
        assertThat((byte[]) row.get("ip_hash")).hasSize(32);
        assertThat(new String((byte[]) row.get("ip_hash"), java.nio.charset.StandardCharsets.ISO_8859_1))
                .doesNotContain("198.51.100.7");
        assertThat(row.get("user_agent")).isEqualTo("test-navigateur");
        assertThat(row.get("session_id")).isNotNull();

        assertThatThrownBy(() -> jdbc.update("update identity.security_events set type = 'MFA_VERIFIED'"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ajout seul");
        assertThatThrownBy(() -> jdbc.update("delete from identity.security_events"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ajout seul");

        // Seule la purge des lignes de plus d'un an est permise.
        UUID old = UUID.randomUUID();
        jdbc.update(
                "insert into identity.security_events (id, account_id, type, created_at) values (?, ?, 'STEP_UP', now() - interval '2 years')",
                old,
                account.id());
        assertThat(jdbc.update("delete from identity.security_events where id = ?", old))
                .isEqualTo(1);
    }

    @Test
    void rotationReencryptsSecretsWithTheActiveKey() throws Exception {
        String secret = startSetup();
        // Une ligne chiffrée par une ancienne version de clé, comme avant un changement de clé active.
        var previous = new SecretCipher(Map.of(1, filledKey(1), 2, filledKey(2)), 1);
        var rotated = new SecretCipher(Map.of(1, filledKey(1), 2, filledKey(2)), 2);
        var stored = previous.encrypt(Base32.decode(secret), account.id());
        jdbc.update(
                "update identity.totp_credentials set secret_ciphertext = ?, key_version = 1 where account_id = ?",
                stored.data(),
                account.id());

        int done = new SecretRotation(store, rotated).reencrypt();

        assertThat(done).isEqualTo(1);
        var row = store.find(account.id()).orElseThrow();
        assertThat(row.secret().keyVersion()).isEqualTo(2);
        assertThat(rotated.decrypt(row.secret(), account.id())).isEqualTo(Base32.decode(secret));
        assertThat(new SecretRotation(store, rotated).reencrypt()).isZero();
    }

    private static byte[] filledKey(int value) {
        byte[] key = new byte[32];
        java.util.Arrays.fill(key, (byte) value);
        return key;
    }
}
