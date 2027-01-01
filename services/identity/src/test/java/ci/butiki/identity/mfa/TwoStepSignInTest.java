package ci.butiki.identity.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import ci.butiki.identity.Csrf;
import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.ShopMembership;
import ci.butiki.identity.account.ShopMembershipRepository;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.sms.SmsSender;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Connexion en deux temps par HTTP, avec PostgreSQL et Valkey réels : la session ouverte par le premier facteur reste
 * restreinte tant que le code de l'application (ou un code de secours) n'a pas été saisi.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.sms.provider=test",
            "butiki.mail.provider=test",
            "butiki.jwt.issuer=https://api.butiki.test",
            "butiki.security.issuer=https://api.butiki.test"
        })
@Import({TestcontainersConfiguration.class, TwoStepSignInTest.Captured.class})
class TwoStepSignInTest {

    private static final String PHONE = "+2250701020304";
    private static final String EMAIL = "awa.kone@example.ci";
    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");

    @TestConfiguration(proxyBeanMethods = false)
    static class Captured {
        static final List<String> SMS = Collections.synchronizedList(new ArrayList<>());
        static final List<String> MAIL_SUBJECTS = Collections.synchronizedList(new ArrayList<>());

        @Bean
        SmsSender capturingSmsSender() {
            return (phone, text) -> SMS.add(text);
        }

        @Bean
        MailSender capturingMailSender() {
            return (to, subject, text) -> MAIL_SUBJECTS.add(subject);
        }
    }

    /** Réponse d'une connexion ou d'un renouvellement, avec les cookies posés. */
    record Signed(HttpResponse<String> response, Map<String, HttpCookie> cookies) {
        String access() {
            return cookies.get("butiki_access").getValue();
        }

        String refresh() {
            return cookies.get("butiki_refresh").getValue();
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
    ShopMembershipRepository memberships;

    @BeforeEach
    void clean() {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        Captured.SMS.clear();
        Captured.MAIL_SUBJECTS.clear();
    }

    /** Compte avec une boutique, connecté par SMS, qui active la validation depuis cette session. */
    private record Enabled(Signed session, UUID accountId, UUID shopId, String secret, List<String> recovery) {}

    private Enabled enable() throws Exception {
        Signed first = signInSms();
        UUID accountId = account(first);
        UUID shop = UUID.randomUUID();
        memberships.save(ShopMembership.owner(shop, accountId));
        Signed owner = refresh(first.refresh());
        var setup = authed("POST", "/auth/2fa/setup", null, owner);
        assertThat(setup.statusCode()).isEqualTo(200);
        String secret = body(setup).get("secret").asString();
        var confirmed = authed("POST", "/auth/2fa/setup/confirm", "{\"code\":\"" + codeFor(secret, 0) + "\"}", owner);
        assertThat(confirmed.statusCode()).isEqualTo(200);
        List<String> recovery = new ArrayList<>();
        body(confirmed).get("recoveryCodes").forEach(c -> recovery.add(c.asString()));
        return new Enabled(new Signed(confirmed, cookies(confirmed)), accountId, shop, secret, recovery);
    }

    @Test
    void accountWithoutSecondFactorKeepsTheSameTokens() throws Exception {
        UUID shop = UUID.randomUUID();
        Signed first = signInSms();
        memberships.save(ShopMembership.owner(shop, account(first)));

        Jwt jwt = decoder().decode(refresh(first.refresh()).access());

        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER", "SHOP_OWNER");
        assertThat(jwt.getClaimAsString("shop_id")).isEqualTo(shop.toString());
        assertThat(jwt.getClaimAsStringList("amr")).containsExactly("sms");
        var me = body(get("/me", first.access()));
        assertThat(me.get("mfaEnabled").asBoolean()).isFalse();
        assertThat(me.get("mfaRequired").asBoolean()).isFalse();
    }

    @Test
    void staffIsToldBeforeActivationAndNeverBeforeTheCode() throws Exception {
        Signed first = signInSms();
        assertThat(body(get("/me", first.access())).get("staff").asBoolean()).isFalse();
        jdbc.update("update identity.accounts set platform_role = 'ADMIN' where id = ?", account(first));
        var unactivated = body(get("/me", first.access()));
        assertThat(unactivated.get("staff").asBoolean()).isTrue();
        assertThat(unactivated.get("mfaEnabled").asBoolean()).isFalse();

        Enabled enabled = enable();
        jdbc.update("update identity.accounts set platform_role = 'SUPPORT' where id = ?", enabled.accountId());
        Signed restricted = signInSms();
        assertThat(body(get("/me", restricted.access())).get("staff").asBoolean())
                .isFalse();
        var verified = verify(restricted, "{\"code\":\"" + codeFor(enabled.secret(), 1) + "\"}");
        assertThat(body(get("/me", verified.access())).get("staff").asBoolean()).isTrue();
    }

    @Test
    void activatingFromTheCurrentSessionElevatesIt() throws Exception {
        Enabled enabled = enable();

        Jwt jwt = decoder().decode(enabled.session().access());

        assertThat(jwt.getClaimAsStringList("amr")).containsExactly("sms", "otp", "mfa");
        assertThat(jwt.getClaimAsStringList("roles")).contains("SHOP_OWNER");
        assertThat(jwt.getClaimAsInstant("auth_time")).isCloseTo(Instant.now(), within(2, ChronoUnit.MINUTES));
        var me = body(get("/me", enabled.session().access()));
        assertThat(me.get("mfaEnabled").asBoolean()).isTrue();
        assertThat(me.get("mfaRequired").asBoolean()).isFalse();
        assertThat(refresh(enabled.session().refresh()).response().statusCode())
                .as("la session reste complète au renouvellement")
                .isEqualTo(200);
    }

    @Test
    void smsSignInIsRestrictedUntilTheCodeIsEntered() throws Exception {
        Enabled enabled = enable();
        Signed restricted = signInSms();

        Jwt before = decoder().decode(restricted.access());
        assertThat(before.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
        assertThat(before.getClaims()).doesNotContainKey("shop_id");
        assertThat(before.getClaimAsStringList("amr")).containsExactly("sms");
        var me = body(get("/me", restricted.access()));
        assertThat(me.get("mfaEnabled").asBoolean()).isTrue();
        assertThat(me.get("mfaRequired").asBoolean()).isTrue();
        assertThat(authed("GET", "/auth/2fa", null, restricted).statusCode()).isEqualTo(403);
        var refused = authed("POST", "/auth/2fa/disable", "{\"code\":\"123456\"}", restricted);
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(body(refused).get("code").asString()).isEqualTo("mfa.required");
        var phone = authed("POST", "/me/phone", "{\"phone\":\"+2250505050505\"}", restricted);
        assertThat(body(phone).get("code").asString()).isEqualTo("mfa.required");

        var verified = verify(restricted, "{\"code\":\"" + codeFor(enabled.secret(), 1) + "\"}");

        assertThat(verified.response().statusCode()).isEqualTo(200);
        assertThat(body(verified.response()).get("recoveryCodesRemaining").asInt())
                .isEqualTo(10);
        Jwt after = decoder().decode(verified.access());
        assertThat(after.getClaimAsStringList("amr")).containsExactly("sms", "otp", "mfa");
        assertThat(after.getClaimAsStringList("roles")).containsExactly("CUSTOMER", "SHOP_OWNER");
        assertThat(after.getClaimAsString("shop_id")).isEqualTo(enabled.shopId().toString());
        assertThat(after.getClaimAsString("sid")).isEqualTo(before.getClaimAsString("sid"));
        assertThat(after.getClaimAsInstant("auth_time")).isAfterOrEqualTo(before.getClaimAsInstant("auth_time"));
        assertThat(body(get("/me", verified.access())).get("mfaRequired").asBoolean())
                .isFalse();
        assertThat(events(enabled.accountId())).contains("MFA_VERIFIED");
        assertThat(refresh(verified.refresh()).response().statusCode()).isEqualTo(200);
        assertThat(post("/auth/refresh", null, restricted.refresh()).statusCode())
                .as("l'ancien jeton de rafraîchissement a été consommé")
                .isEqualTo(401);
    }

    @Test
    void emailSignInIsRestrictedToo() throws Exception {
        Enabled enabled = enable();
        jdbc.update(
                "update identity.accounts set email = ?, email_verified_at = now() where id = ?",
                EMAIL,
                enabled.accountId());
        post("/auth/email", "{\"email\":\"" + EMAIL + "\"}", null);
        Matcher m = CODE.matcher(Captured.MAIL_SUBJECTS.getLast());
        assertThat(m.find()).isTrue();
        var response =
                post("/auth/email/verify", "{\"email\":\"" + EMAIL + "\",\"code\":\"" + m.group(1) + "\"}", null);
        assertThat(response.statusCode()).isEqualTo(200);
        Signed restricted = new Signed(response, cookies(response));

        Jwt jwt = decoder().decode(restricted.access());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
        assertThat(jwt.getClaimAsStringList("amr")).containsExactly("email");

        var verified = verify(restricted, "{\"code\":\"" + codeFor(enabled.secret(), 1) + "\"}");
        assertThat(decoder().decode(verified.access()).getClaimAsStringList("amr"))
                .containsExactly("email", "otp", "mfa");
    }

    @Test
    void wrongCodeCountsAnAttemptAndLeavesTokensAlone() throws Exception {
        Enabled enabled = enable();
        Signed restricted = signInSms();

        var wrong = verify(restricted, "{\"code\":\"000000\"}");

        assertThat(wrong.response().statusCode()).isEqualTo(400);
        assertThat(body(wrong.response()).get("code").asString()).isEqualTo("mfa.invalid-code");
        assertThat(body(wrong.response()).get("remainingAttempts").asInt()).isEqualTo(4);
        assertThat(wrong.response().headers().allValues("Set-Cookie")).isEmpty();
        assertThat(events(enabled.accountId())).contains("MFA_FAILED");
        assertThat(verify(restricted, "{\"code\":\"" + codeFor(enabled.secret(), 1) + "\"}")
                        .response()
                        .statusCode())
                .as("le même jeton de rafraîchissement sert encore")
                .isEqualTo(200);
    }

    @Test
    void sameCodeCannotBeReplayed() throws Exception {
        Enabled enabled = enable();
        String code = codeFor(enabled.secret(), 1);
        assertThat(verify(signInSms(), "{\"code\":\"" + code + "\"}").response().statusCode())
                .isEqualTo(200);

        var replay = verify(signInSms(), "{\"code\":\"" + code + "\"}");

        assertThat(replay.response().statusCode()).isEqualTo(400);
        assertThat(body(replay.response()).get("code").asString()).isEqualTo("mfa.invalid-code");
    }

    @Test
    void twoSimultaneousVerificationsWithTheSameCodeLetOneThrough() throws Exception {
        Enabled enabled = enable();
        String code = codeFor(enabled.secret(), 1);
        var first = signInSms();
        var second = signInSms();

        var a = http.sendAsync(
                verifyRequest(first.refresh(), "{\"code\":\"" + code + "\"}"), HttpResponse.BodyHandlers.ofString());
        var b = http.sendAsync(
                verifyRequest(second.refresh(), "{\"code\":\"" + code + "\"}"), HttpResponse.BodyHandlers.ofString());

        var statuses = List.of(a.join().statusCode(), b.join().statusCode());
        assertThat(statuses).containsExactlyInAnyOrder(200, 400);
    }

    @Test
    void recoveryCodeWorksOnce() throws Exception {
        Enabled enabled = enable();
        String recovery = enabled.recovery().getFirst();

        var verified = verify(signInSms(), "{\"recoveryCode\":\"" + recovery + "\"}");

        assertThat(verified.response().statusCode()).isEqualTo(200);
        assertThat(body(verified.response()).get("recoveryCodesRemaining").asInt())
                .isEqualTo(9);
        assertThat(decoder().decode(verified.access()).getClaimAsStringList("amr"))
                .containsExactly("sms", "recovery", "mfa");
        assertThat(events(enabled.accountId())).contains("RECOVERY_CODE_USED", "MFA_VERIFIED");

        var again = verify(signInSms(), "{\"recoveryCode\":\"" + recovery + "\"}");
        assertThat(again.response().statusCode()).isEqualTo(400);
        assertThat(body(again.response()).get("code").asString()).isEqualTo("mfa.invalid-code");
    }

    @Test
    void fiveWrongCodesLockThenTheLockDoubles() throws Exception {
        Enabled enabled = enable();
        Signed restricted = signInSms();
        HttpResponse<String> last = null;
        for (int i = 0; i < 5; i++) {
            last = verify(restricted, "{\"code\":\"000000\"}").response();
        }

        assertThat(last.statusCode()).isEqualTo(429);
        assertThat(body(last).get("code").asString()).isEqualTo("mfa.locked");
        assertThat(Long.parseLong(last.headers().firstValue("Retry-After").orElseThrow()))
                .isBetween(890L, 900L);
        assertThat(verify(restricted, "{\"code\":\"" + codeFor(enabled.secret(), 1) + "\"}")
                        .response()
                        .statusCode())
                .as("bloqué, même avec le bon code")
                .isEqualTo(429);

        redis.delete(Lockouts.key("lock", enabled.accountId()));
        redis.delete(Lockouts.key("attempts", enabled.accountId()));
        for (int i = 0; i < 5; i++) {
            last = verify(restricted, "{\"code\":\"000000\"}").response();
        }
        assertThat(last.statusCode()).isEqualTo(429);
        assertThat(Long.parseLong(last.headers().firstValue("Retry-After").orElseThrow()))
                .isBetween(1790L, 1800L);
    }

    @Test
    void otherSessionsLoseTheirRightsAtTheirNextRefresh() throws Exception {
        UUID shop = UUID.randomUUID();
        Signed other = signInSms();
        memberships.save(ShopMembership.owner(shop, account(other)));
        Signed active = refresh(signInSms().refresh());
        var setup = authed("POST", "/auth/2fa/setup", null, active);
        String secret = body(setup).get("secret").asString();
        assertThat(authed("POST", "/auth/2fa/setup/confirm", "{\"code\":\"" + codeFor(secret, 0) + "\"}", active)
                        .statusCode())
                .isEqualTo(200);

        Jwt jwt = decoder().decode(refresh(other.refresh()).access());

        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
        assertThat(jwt.getClaims()).doesNotContainKey("shop_id");
    }

    @Test
    void stepUpBringsAuthTimeUpToDate() throws Exception {
        Enabled enabled = enable();
        jdbc.update("update identity.sessions set authenticated_at = now() - interval '2 hours'");
        Signed renewed = refresh(enabled.session().refresh());
        assertThat(decoder().decode(renewed.access()).getClaimAsInstant("auth_time"))
                .isBefore(Instant.now().minus(1, ChronoUnit.HOURS));

        var stepUp = verify(renewed, "{\"code\":\"" + codeFor(enabled.secret(), 1) + "\"}");

        assertThat(stepUp.response().statusCode()).isEqualTo(200);
        Jwt jwt = decoder().decode(stepUp.access());
        assertThat(jwt.getClaimAsInstant("auth_time")).isCloseTo(Instant.now(), within(2, ChronoUnit.MINUTES));
        assertThat(jwt.getClaimAsStringList("amr")).containsExactly("sms", "otp", "mfa");
        assertThat(events(enabled.accountId())).contains("STEP_UP").doesNotContain("MFA_VERIFIED");
        assertThat(refresh(stepUp.refresh()).response().statusCode()).isEqualTo(200);
    }

    @Test
    void reusedRefreshTokenDuringVerifyClosesTheSession() throws Exception {
        Enabled enabled = enable();
        Signed restricted = signInSms();
        refresh(restricted.refresh());
        jdbc.update("update identity.refresh_tokens set used_at = now() - interval '1 hour' where used_at is not null");

        var stolen = verify(restricted, "{\"code\":\"" + codeFor(enabled.secret(), 1) + "\"}");

        assertThat(stolen.response().statusCode()).isEqualTo(401);
        assertThat(body(stolen.response()).get("code").asString()).isEqualTo("session.reused");
        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.sessions where revoked_reason = 'REUSE_DETECTED'",
                        Integer.class))
                .isEqualTo(1);
    }

    @Test
    void verifyWithoutSecondFactorOrWithoutSessionIsRefused() throws Exception {
        Signed plain = signInSms();
        var notEnabled = verify(plain, "{\"code\":\"123456\"}");
        assertThat(notEnabled.response().statusCode()).isEqualTo(409);
        assertThat(body(notEnabled.response()).get("code").asString()).isEqualTo("mfa.not-enabled");

        var missing = post("/auth/2fa/verify", "{\"code\":\"123456\"}", null);
        assertThat(missing.statusCode()).isEqualTo(401);
        assertThat(body(missing).get("code").asString()).isEqualTo("session.missing");
    }

    @Test
    void disablingForgetsTheSecondFactorInSessions() throws Exception {
        Enabled enabled = enable();
        var disabled = authed(
                "POST",
                "/auth/2fa/disable",
                "{\"recoveryCode\":\"" + enabled.recovery().getFirst() + "\"}",
                enabled.session());
        assertThat(disabled.statusCode()).isEqualTo(204);

        assertThat(jdbc.queryForObject(
                        "select amr from identity.sessions where id = ?::uuid",
                        String.class,
                        decoder().decode(enabled.session().access()).getClaimAsString("sid")))
                .isEqualTo("{sms}");
        Jwt jwt = decoder().decode(refresh(enabled.session().refresh()).access());
        assertThat(jwt.getClaimAsStringList("roles")).contains("SHOP_OWNER");
    }

    @Test
    void aStorefrontSessionHasNoShopNorTeamRightsEvenAfterTheCode() throws Exception {
        Enabled enabled = enable();
        jdbc.update("update identity.accounts set platform_role = 'ADMIN' where id = ?", enabled.accountId());
        Signed storefront = signInSms("STOREFRONT");

        Jwt before = decoder().decode(storefront.access());
        assertThat(before.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
        assertThat(before.getClaims()).doesNotContainKey("shop_id").containsEntry("mfa_pending", true);

        var verified = verify(storefront, "{\"code\":\"" + codeFor(enabled.secret(), 1) + "\"}");

        assertThat(verified.response().statusCode()).isEqualTo(200);
        assertStorefrontOnly(decoder().decode(verified.access()));
        var switched = post("/auth/shop", "{\"shopId\":\"" + enabled.shopId() + "\"}", verified.refresh());
        assertThat(switched.statusCode()).isEqualTo(403);
        assertThat(body(switched).get("code").asString()).isEqualTo("shop.not-member");
        Signed renewed = refresh(verified.refresh());
        assertStorefrontOnly(decoder().decode(renewed.access()));
        assertStorefrontOnly(decoder().decode(refresh(renewed.refresh()).access()));
    }

    private void assertStorefrontOnly(Jwt jwt) {
        assertThat(jwt.getClaimAsStringList("amr")).contains("mfa");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
        assertThat(jwt.getClaims()).doesNotContainKeys("shop_id", "shop_permissions", "mfa_pending");
    }

    // --- aides ---

    private String codeFor(String secret, int offset) {
        return Totp.code(Base32.decode(secret), Totp.stepAt(Instant.now()) + offset);
    }

    private List<String> events(UUID accountId) {
        return jdbc.queryForList(
                "select type from identity.security_events where account_id = ? order by created_at, id",
                String.class,
                accountId);
    }

    private UUID account(Signed signed) {
        return UUID.fromString(body(signed.response()).get("accountId").asString());
    }

    private Signed signInSms() throws Exception {
        return signInSms(null);
    }

    private Signed signInSms(String scope) throws Exception {
        // Une nouvelle demande de code n'est permise qu'une minute après la précédente.
        redis.delete(redis.keys("otp:*"));
        post("/auth/otp", "{\"phone\":\"" + PHONE + "\"}", null);
        Matcher m = CODE.matcher(Captured.SMS.getLast());
        assertThat(m.find()).isTrue();
        String asked = scope == null ? "" : ",\"scope\":\"" + scope + "\"";
        var response = post(
                "/auth/otp/verify", "{\"phone\":\"" + PHONE + "\",\"code\":\"" + m.group(1) + "\"" + asked + "}", null);
        assertThat(response.statusCode()).isEqualTo(200);
        return new Signed(response, cookies(response));
    }

    private Signed refresh(String refreshToken) throws Exception {
        var response = post("/auth/refresh", null, refreshToken);
        assertThat(response.statusCode()).isEqualTo(200);
        return new Signed(response, cookies(response));
    }

    private Signed verify(Signed from, String body) throws Exception {
        var response = http.send(verifyRequest(from.refresh(), body), HttpResponse.BodyHandlers.ofString());
        return new Signed(response, cookies(response));
    }

    private HttpRequest verifyRequest(String refreshToken, String body) {
        return HttpRequest.newBuilder(uri("/auth/2fa/verify"))
                .header("Content-Type", "application/json")
                .header("X-Client-Ip", "198.51.100.7")
                .header("Cookie", Csrf.cookies("butiki_refresh=" + refreshToken))
                .header(Csrf.HEADER, Csrf.TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
    }

    private HttpResponse<String> post(String path, String body, String refreshToken) throws Exception {
        var request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .header("User-Agent", "TwoStepSignInTest/1.0")
                .header("X-Client-Ip", "198.51.100.7")
                .header("Cookie", refreshToken == null ? Csrf.COOKIE : Csrf.cookies("butiki_refresh=" + refreshToken))
                .header(Csrf.HEADER, Csrf.TOKEN)
                .POST(body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Requête portant les deux cookies de la session, comme le navigateur. */
    private HttpResponse<String> authed(String method, String path, String body, Signed session) throws Exception {
        var request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .header("X-Client-Ip", "198.51.100.7")
                .header(
                        "Cookie",
                        Csrf.cookies("butiki_access=" + session.access(), "butiki_refresh=" + session.refresh()))
                .header(Csrf.HEADER, Csrf.TOKEN)
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String access) throws Exception {
        return http.send(
                HttpRequest.newBuilder(uri(path))
                        .header("Cookie", "butiki_access=" + access)
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private NimbusJwtDecoder decoder() {
        return NimbusJwtDecoder.withJwkSetUri("http://localhost:" + port + "/.well-known/jwks.json")
                .build();
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static Map<String, HttpCookie> cookies(HttpResponse<?> response) {
        return response.headers().allValues("Set-Cookie").stream()
                .flatMap(header -> HttpCookie.parse(header).stream())
                .collect(Collectors.toMap(HttpCookie::getName, c -> c, (a, b) -> b));
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }
}
