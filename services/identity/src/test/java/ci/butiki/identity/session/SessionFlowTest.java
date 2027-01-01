package ci.butiki.identity.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import ci.butiki.identity.Csrf;
import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.account.ShopMembership;
import ci.butiki.identity.account.ShopMembershipRepository;
import ci.butiki.identity.sms.SmsSender;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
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
 * Sessions par HTTP, avec PostgreSQL et Valkey réels : connexion par SMS, cookies, JWT vérifié avec le JWKS publié,
 * rotation et réutilisation des jetons de rafraîchissement.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.sms.provider=test",
            // Comme en production : le navigateur passe par /api (le proxy retire ce préfixe).
            "butiki.cookies.refresh-path=/api/auth",
            // Émis et vérifié : en production, les deux viennent de JWT_ISSUER.
            "butiki.jwt.issuer=https://api.butiki.test",
            "butiki.security.issuer=https://api.butiki.test"
        })
@Import({TestcontainersConfiguration.class, SessionFlowTest.CapturedSms.class})
class SessionFlowTest {

    private static final String PHONE = "+2250701020304";
    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");

    @TestConfiguration(proxyBeanMethods = false)
    static class CapturedSms {
        static final List<String> SENT = new ArrayList<>();

        @Bean
        SmsSender capturingSmsSender() {
            return (phone, text) -> SENT.add(text);
        }
    }

    /** Cookies posés par une réponse, par nom. */
    record SignIn(HttpResponse<String> response, Map<String, HttpCookie> cookies) {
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
    AccountRepository accounts;

    @Autowired
    ShopMembershipRepository memberships;

    @Autowired
    SessionPurge purge;

    @BeforeEach
    void clean() {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        CapturedSms.SENT.clear();
    }

    @Test
    void signInSetsHttpOnlyCookies() throws Exception {
        SignIn signIn = signIn(PHONE);

        assertThat(signIn.response().statusCode()).isEqualTo(200);
        assertThat(body(signIn.response()).get("expiresInSeconds").asLong()).isBetween(890L, 900L);

        List<String> setCookies = signIn.response().headers().allValues("Set-Cookie");
        assertThat(setCookies)
                .hasSize(2)
                .allSatisfy(c ->
                        assertThat(c).contains("HttpOnly").contains("Secure").contains("SameSite=Lax"));
        HttpCookie access = signIn.cookies().get("butiki_access");
        HttpCookie refresh = signIn.cookies().get("butiki_refresh");
        assertThat(access.getPath()).isEqualTo("/");
        assertThat(access.getMaxAge()).isBetween(890L, 900L);
        assertThat(refresh.getPath()).as("envoyé seulement là où il sert").isEqualTo("/api/auth");
        assertThat(refresh.getMaxAge()).isBetween(30L * 24 * 3600 - 10, 30L * 24 * 3600);
    }

    @Test
    void accessTokenIsVerifiableWithPublishedKeys() throws Exception {
        SignIn signIn = signIn(PHONE);
        UUID accountId =
                UUID.fromString(body(signIn.response()).get("accountId").asString());

        Jwt jwt = decoder().decode(signIn.access());

        assertThat(jwt.getHeaders()).containsEntry("alg", "RS256").containsKey("kid");
        assertThat(jwt.getSubject()).isEqualTo(accountId.toString());
        assertThat(jwt.getIssuer()).hasToString("https://api.butiki.test");
        assertThat(jwt.getAudience()).containsExactly("butiki");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
        assertThat(jwt.getClaims()).doesNotContainKey("shop_id").containsKey("sid");
        assertThat(jwt.getId()).isNotBlank();
        assertThat(jwt.getExpiresAt()).isEqualTo(jwt.getIssuedAt().plusSeconds(900));
    }

    @Test
    void tokenCarriesOwnedShopFirstButNotThePlatformRoleWithoutTheSecondFactor() throws Exception {
        Account account = Account.withPhone(PHONE);
        account.assignPlatformRole(Role.SUPPORT);
        UUID accountId = accounts.save(account).id();
        UUID workplace = UUID.randomUUID();
        UUID ownShop = UUID.randomUUID();
        memberships.save(ShopMembership.staff(workplace, accountId));
        memberships.save(ShopMembership.owner(ownShop, accountId));

        Jwt jwt = decoder().decode(signIn(PHONE).access());

        assertThat(jwt.getClaimAsString("shop_id")).isEqualTo(ownShop.toString());
        // SUPPORT et ADMIN ne sont donnés qu'à une session qui a saisi le second facteur (voir PlatformRolesTest).
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER", "SHOP_OWNER");
    }

    @Test
    void refreshRotatesTokensAndRereadsRoles() throws Exception {
        SignIn signIn = signIn(PHONE);
        UUID accountId =
                UUID.fromString(body(signIn.response()).get("accountId").asString());
        UUID shop = UUID.randomUUID();
        memberships.save(ShopMembership.staff(shop, accountId));

        SignIn refreshed = refresh(signIn.refresh());

        assertThat(refreshed.response().statusCode()).isEqualTo(200);
        assertThat(refreshed.refresh()).isNotEqualTo(signIn.refresh());
        Jwt before = decoder().decode(signIn.access());
        Jwt after = decoder().decode(refreshed.access());
        assertThat(after.getClaimAsString("sid")).isEqualTo(before.getClaimAsString("sid"));
        // Un renouvellement ne vaut pas une connexion (quelques millisecondes d'écart avec l'horloge de la base).
        assertThat(after.getClaimAsInstant("auth_time"))
                .isCloseTo(before.getClaimAsInstant("auth_time"), within(2, ChronoUnit.SECONDS));
        assertThat(after.getClaimAsString("shop_id")).isEqualTo(shop.toString());
        assertThat(after.getClaimAsStringList("roles")).contains("SHOP_STAFF");

        assertThat(refresh(refreshed.refresh()).response().statusCode())
                .as("le nouveau jeton sert à son tour")
                .isEqualTo(200);
    }

    @Test
    void justRotatedTokenIsRefusedWithoutClosingTheSession() throws Exception {
        SignIn signIn = signIn(PHONE);
        SignIn refreshed = refresh(signIn.refresh());

        SignIn late = refresh(signIn.refresh());

        assertThat(late.response().statusCode()).isEqualTo(401);
        assertThat(code(late)).isEqualTo("session.superseded");
        assertThat(late.response().headers().allValues("Set-Cookie"))
                .as("le navigateur a déjà les bons cookies")
                .isEmpty();
        assertThat(refresh(refreshed.refresh()).response().statusCode()).isEqualTo(200);
    }

    @Test
    void reusedTokenClosesTheWholeSession() throws Exception {
        SignIn signIn = signIn(PHONE);
        SignIn refreshed = refresh(signIn.refresh());
        // L'échange date de plus que le délai de grâce : son retour ne s'explique que par une copie.
        jdbc.update("update identity.refresh_tokens set used_at = now() - interval '1 hour' where used_at is not null");

        SignIn stolen = refresh(signIn.refresh());

        assertThat(stolen.response().statusCode()).isEqualTo(401);
        assertThat(code(stolen)).isEqualTo("session.reused");
        assertThat(stolen.cookies().get("butiki_refresh").getMaxAge()).isZero();
        assertThat(jdbc.queryForObject("select revoked_reason from identity.sessions", String.class))
                .isEqualTo("REUSE_DETECTED");

        SignIn legitimate = refresh(refreshed.refresh());
        assertThat(legitimate.response().statusCode())
                .as("le jeton courant ne vaut plus rien non plus")
                .isEqualTo(401);
        assertThat(code(legitimate)).isEqualTo("session.invalid");
    }

    @Test
    void concurrentRefreshesWithSameTokenLetOnlyOneThrough() throws Exception {
        String token = signIn(PHONE).refresh();

        var requests = new ArrayList<CompletableFuture<HttpResponse<String>>>();
        for (int i = 0; i < 4; i++) {
            requests.add(http.sendAsync(refreshRequest(token), HttpResponse.BodyHandlers.ofString()));
        }
        var statuses = requests.stream()
                .map(CompletableFuture::join)
                .map(HttpResponse::statusCode)
                .toList();

        assertThat(statuses).containsOnlyOnce(200).filteredOn(s -> s != 200).containsOnly(401);
        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.sessions where revoked_at is null", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void logoutClosesSessionAndClearsCookies() throws Exception {
        SignIn signIn = signIn(PHONE);

        var logout = http.send(
                HttpRequest.newBuilder(uri("/auth/logout"))
                        .header("Cookie", Csrf.cookies("butiki_refresh=" + signIn.refresh()))
                        .header(Csrf.HEADER, Csrf.TOKEN)
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat(cookies(logout).values())
                .hasSize(2)
                .allSatisfy(c -> assertThat(c.getMaxAge()).isZero());
        assertThat(cookies(logout).get("butiki_refresh").getPath()).isEqualTo("/api/auth");
        SignIn after = refresh(signIn.refresh());
        assertThat(after.response().statusCode()).isEqualTo(401);
        assertThat(code(after)).isEqualTo("session.invalid");
        assertThat(jdbc.queryForObject("select revoked_reason from identity.sessions", String.class))
                .isEqualTo("LOGOUT");
    }

    @Test
    void logoutWithoutCookieStillSucceeds() throws Exception {
        var logout = http.send(
                HttpRequest.newBuilder(uri("/auth/logout"))
                        .header("Cookie", Csrf.COOKIE)
                        .header(Csrf.HEADER, Csrf.TOKEN)
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(logout.statusCode()).isEqualTo(204);
    }

    @Test
    void logoutWithOnlyTheAccessTokenClosesItsSession() throws Exception {
        SignIn signIn = signIn(PHONE);
        SignIn other = signIn("+2250505050505");
        String sid = decoder().decode(signIn.access()).getClaimAsString("sid");

        assertThat(logout("butiki_access=" + signIn.access()).statusCode()).isEqualTo(204);

        assertThat(code(refresh(signIn.refresh()))).isEqualTo("session.invalid");
        assertThat(redis.hasKey("auth:revoked-session:" + sid)).isTrue();
        assertThat(jdbc.queryForList(
                        "select revoked_reason from identity.sessions where revoked_at is not null", String.class))
                .containsExactly("LOGOUT");
        assertThat(refresh(other.refresh()).response().statusCode())
                .as("les autres sessions restent ouvertes")
                .isEqualTo(200);
    }

    @Test
    void logoutWithAnInvalidAccessTokenClosesNothing() throws Exception {
        SignIn signIn = signIn(PHONE);

        assertThat(logout("butiki_access=" + signIn.access() + "x").statusCode())
                .isEqualTo(204);

        assertThat(refresh(signIn.refresh()).response().statusCode()).isEqualTo(200);
    }

    @Test
    void refreshWithoutOrWithUnknownTokenIsUnauthorized() throws Exception {
        var missing = http.send(
                HttpRequest.newBuilder(uri("/auth/refresh"))
                        .header("Cookie", Csrf.COOKIE)
                        .header(Csrf.HEADER, Csrf.TOKEN)
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(missing.statusCode()).isEqualTo(401);
        assertThat(body(missing).get("code").asString()).isEqualTo("session.missing");

        SignIn unknown = refresh("pas-un-vrai-jeton");
        assertThat(unknown.response().statusCode()).isEqualTo(401);
        assertThat(code(unknown)).isEqualTo("session.invalid");
    }

    @Test
    void expiredRefreshTokenIsRefused() throws Exception {
        SignIn signIn = signIn(PHONE);
        jdbc.update("update identity.refresh_tokens set expires_at = now() - interval '1 second'");

        SignIn refreshed = refresh(signIn.refresh());
        assertThat(refreshed.response().statusCode()).isEqualTo(401);
        assertThat(code(refreshed)).isEqualTo("session.invalid");
    }

    @Test
    void suspendedAccountCannotRefresh() throws Exception {
        SignIn signIn = signIn(PHONE);
        Account account = accounts.findByPhone(PHONE).orElseThrow();
        account.suspend();
        accounts.save(account);

        SignIn refreshed = refresh(signIn.refresh());

        assertThat(refreshed.response().statusCode()).isEqualTo(403);
        assertThat(code(refreshed)).isEqualTo("account.suspended");
        assertThat(jdbc.queryForObject("select revoked_reason from identity.sessions", String.class))
                .isEqualTo("ACCOUNT_SUSPENDED");
    }

    @Test
    void storesOnlyTheHashOfRefreshTokens() throws Exception {
        SignIn signIn = signIn(PHONE);

        byte[] stored = jdbc.queryForObject("select token_hash from identity.refresh_tokens", byte[].class);
        assertThat(stored).isEqualTo(SessionService.hash(signIn.refresh()));
        assertThat(HexFormat.of().formatHex(stored)).doesNotContain(signIn.refresh());
        assertThat(jdbc.queryForObject("select user_agent from identity.sessions", String.class))
                .isEqualTo("SessionFlowTest/1.0");
    }

    @Test
    void purgeDeletesExpiredTokensAndSessions() throws Exception {
        signIn(PHONE);
        signIn("+2250505050505");
        jdbc.update(
                "update identity.sessions set expires_at = now() - interval '1 day'"
                        + " where account_id = (select id from identity.accounts where phone = ?)",
                PHONE);
        jdbc.update("update identity.refresh_tokens set expires_at = now() - interval '1 day'"
                + " where session_id in (select id from identity.sessions where expires_at < now())");

        purge.purge();

        assertThat(jdbc.queryForObject("select count(*) from identity.sessions", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from identity.refresh_tokens", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void meNeedsAValidAccessToken() throws Exception {
        SignIn signIn = signIn(PHONE);

        var me = get("/me", "butiki_access=" + signIn.access());
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(body(me).get("phone").asString()).isEqualTo(PHONE);
        assertThat(body(me).get("roles").get(0).asString()).isEqualTo("CUSTOMER");

        var anonymous = get("/me", null);
        assertThat(anonymous.statusCode()).isEqualTo(401);
        assertThat(body(anonymous).get("code").asString()).isEqualTo("auth.required");
        assertThat(get("/me", "butiki_access=" + signIn.access() + "x").statusCode())
                .isEqualTo(401);
    }

    @Test
    void loginIgnoresAStaleAccessCookie() throws Exception {
        var request = HttpRequest.newBuilder(uri("/auth/otp"))
                .header("Content-Type", "application/json")
                .header("Cookie", Csrf.cookies("butiki_access=jeton.perime.invalide"))
                .header(Csrf.HEADER, Csrf.TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString("{\"phone\":\"" + PHONE + "\"}"))
                .build();

        assertThat(http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode())
                .isEqualTo(202);
    }

    @Test
    void postsWithoutTheCsrfTokenAreRefused() throws Exception {
        SignIn signIn = signIn(PHONE);

        var forged = http.send(
                HttpRequest.newBuilder(uri("/auth/logout"))
                        .header("Cookie", "butiki_refresh=" + signIn.refresh())
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(forged.statusCode()).isEqualTo(403);
        assertThat(body(forged).get("code").asString()).isEqualTo("auth.csrf");
        assertThat(refresh(signIn.refresh()).response().statusCode())
                .as("la session n'a pas été fermée")
                .isEqualTo(200);
    }

    @Test
    void csrfEndpointSetsAReadableCookie() throws Exception {
        var response = get("/auth/csrf", null);

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.headers().firstValue("Set-Cookie"))
                .hasValueSatisfying(c -> assertThat(c)
                        .startsWith("XSRF-TOKEN=")
                        .contains("Path=/", "SameSite=Lax")
                        .doesNotContain("HttpOnly"));
    }

    @Test
    void closedSessionsArePublishedForTheGateway() throws Exception {
        SignIn signIn = signIn(PHONE);
        String sid = decoder().decode(signIn.access()).getClaimAsString("sid");
        String key = "auth:revoked-session:" + sid;
        assertThat(redis.hasKey(key)).isFalse();

        http.send(
                HttpRequest.newBuilder(uri("/auth/logout"))
                        .header("Cookie", Csrf.cookies("butiki_refresh=" + signIn.refresh()))
                        .header(Csrf.HEADER, Csrf.TOKEN)
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(redis.hasKey(key)).isTrue();
        assertThat(redis.getExpire(key))
                .as("le temps qu'expirent ses jetons d'accès")
                .isBetween(890L, 900L);
    }

    @Test
    void reuseDetectionAlsoPublishesTheSession() throws Exception {
        SignIn signIn = signIn(PHONE);
        String sid = decoder().decode(signIn.access()).getClaimAsString("sid");
        refresh(signIn.refresh());
        jdbc.update("update identity.refresh_tokens set used_at = now() - interval '1 hour' where used_at is not null");

        refresh(signIn.refresh());

        assertThat(redis.hasKey("auth:revoked-session:" + sid)).isTrue();
    }

    @Test
    void connectedDevicesAreListedAndClosedOneByOne() throws Exception {
        SignIn here = signIn(PHONE);
        redis.delete(redis.keys("*"));
        SignIn phone = signIn(PHONE);
        SignIn stranger = signIn("+2250505050505");
        String currentId = sid(here);
        String otherId = sid(phone);

        var list = get("/me/sessions", "butiki_access=" + here.access());

        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(body(list).size()).isEqualTo(2);
        assertThat(list.body())
                .contains(currentId, otherId, "SessionFlowTest/1.0")
                .doesNotContain(sid(stranger));
        assertThat(body(list)
                        .valueStream()
                        .filter(d -> d.get("current").asBoolean())
                        .map(d -> d.get("id").asString()))
                .containsExactly(currentId);

        for (String unknown : List.of(sid(stranger), UUID.randomUUID().toString())) {
            var refused = delete("/me/sessions/" + unknown, here);
            assertThat(refused.statusCode()).isEqualTo(404);
            assertThat(body(refused).get("code").asString()).isEqualTo("session.unknown");
        }
        var itself = delete("/me/sessions/" + currentId, here);
        assertThat(itself.statusCode()).isEqualTo(409);
        assertThat(body(itself).get("code").asString()).isEqualTo("session.current");

        assertThat(delete("/me/sessions/" + otherId, here).statusCode()).isEqualTo(204);

        assertThat(redis.hasKey("auth:revoked-session:" + otherId))
                .as("la passerelle refuse ses jetons d'accès")
                .isTrue();
        assertThat(code(refresh(phone.refresh()))).isEqualTo("session.invalid");
        assertThat(jdbc.queryForObject(
                        "select revoked_reason from identity.sessions where id = ?::uuid", String.class, otherId))
                .isEqualTo("REVOKED_BY_USER");
        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.security_events where type = 'SESSION_REVOKED'"
                                + " and session_id = ?::uuid",
                        Integer.class,
                        otherId))
                .isEqualTo(1);
        assertThat(refresh(stranger.refresh()).response().statusCode()).isEqualTo(200);
    }

    @Test
    void closingTheOtherDevicesKeepsThisOne() throws Exception {
        SignIn here = signIn(PHONE);
        redis.delete(redis.keys("*"));
        SignIn phone = signIn(PHONE);

        assertThat(delete("/me/sessions", here).statusCode()).isEqualTo(204);

        assertThat(redis.hasKey("auth:revoked-session:" + sid(phone))).isTrue();
        assertThat(redis.hasKey("auth:revoked-session:" + sid(here))).isFalse();
        assertThat(code(refresh(phone.refresh()))).isEqualTo("session.invalid");
        assertThat(refresh(here.refresh()).response().statusCode()).isEqualTo(200);
    }

    @Test
    void aRestrictedSessionCannotTouchTheDevices() throws Exception {
        SignIn signIn = signIn(PHONE);
        jdbc.update("insert into identity.totp_credentials (account_id, secret_ciphertext, key_version, confirmed_at)"
                + " select id, decode(repeat('00', 48), 'hex'), 1, now() from identity.accounts");

        var list = get("/me/sessions", "butiki_access=" + signIn.access());

        assertThat(list.statusCode()).isEqualTo(403);
        assertThat(body(list).get("code").asString()).isEqualTo("mfa.required");
        assertThat(delete("/me/sessions", signIn).statusCode()).isEqualTo(403);
    }

    private String sid(SignIn signIn) {
        return decoder().decode(signIn.access()).getClaimAsString("sid");
    }

    private HttpResponse<String> delete(String path, SignIn signIn) throws Exception {
        return http.send(
                HttpRequest.newBuilder(uri(path))
                        .header("Cookie", Csrf.cookies("butiki_access=" + signIn.access()))
                        .header(Csrf.HEADER, Csrf.TOKEN)
                        .DELETE()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String cookie) throws Exception {
        var request = HttpRequest.newBuilder(uri(path));
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> logout(String cookie) throws Exception {
        return http.send(
                HttpRequest.newBuilder(uri("/auth/logout"))
                        .header("Cookie", Csrf.cookies(cookie))
                        .header(Csrf.HEADER, Csrf.TOKEN)
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private SignIn signIn(String phone) throws Exception {
        post("/auth/otp", "{\"phone\":\"" + phone + "\"}");
        Matcher m = CODE.matcher(CapturedSms.SENT.getLast());
        assertThat(m.find()).isTrue();
        var response = post("/auth/otp/verify", "{\"phone\":\"" + phone + "\",\"code\":\"" + m.group(1) + "\"}");
        return new SignIn(response, cookies(response));
    }

    private SignIn refresh(String refreshToken) throws Exception {
        var response = http.send(refreshRequest(refreshToken), HttpResponse.BodyHandlers.ofString());
        return new SignIn(response, cookies(response));
    }

    private HttpRequest refreshRequest(String refreshToken) {
        return HttpRequest.newBuilder(uri("/auth/refresh"))
                .header("Cookie", Csrf.cookies("butiki_refresh=" + refreshToken))
                .header(Csrf.HEADER, Csrf.TOKEN)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return http.send(
                HttpRequest.newBuilder(uri(path))
                        .header("Content-Type", "application/json")
                        .header("User-Agent", "SessionFlowTest/1.0")
                        .header("X-Client-Ip", "198.51.100.7")
                        .header("Cookie", Csrf.COOKIE)
                        .header(Csrf.HEADER, Csrf.TOKEN)
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private NimbusJwtDecoder decoder() {
        // Comme le fera chaque service : seule l'adresse du JWKS est connue, aucune clé partagée.
        return NimbusJwtDecoder.withJwkSetUri("http://localhost:" + port + "/.well-known/jwks.json")
                .build();
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static Map<String, HttpCookie> cookies(HttpResponse<?> response) {
        return response.headers().allValues("Set-Cookie").stream()
                .flatMap(header -> HttpCookie.parse(header).stream())
                .collect(Collectors.toMap(HttpCookie::getName, c -> c));
    }

    private String code(SignIn signIn) {
        return body(signIn.response()).get("code").asString();
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }
}
