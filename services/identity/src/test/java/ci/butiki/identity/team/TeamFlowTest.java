package ci.butiki.identity.team;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.identity.Csrf;
import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.sms.SmsSender;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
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
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

/** Inviter, accepter, retirer : jeton à usage unique, contact vérifié, plafond, isolation entre boutiques. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.sms.provider=test",
            "butiki.mail.provider=test",
            "butiki.jwt.issuer=https://api.butiki.test",
            "butiki.security.issuer=https://api.butiki.test"
        })
@Import({TestcontainersConfiguration.class, TeamFlowTest.Captured.class})
class TeamFlowTest {

    private static final String OWNER_PHONE = "+2250701020311";
    private static final String STAFF_PHONE = "+2250701020312";
    private static final String OTHER_PHONE = "+2250701020313";
    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");

    @TestConfiguration(proxyBeanMethods = false)
    static class Captured {
        static final List<String> SMS = new CopyOnWriteArrayList<>();
        static final List<String> MAILS = new CopyOnWriteArrayList<>();

        @Bean
        SmsSender capturingSmsSender() {
            return (phone, text) -> SMS.add(text);
        }

        @Bean
        @Primary
        MailSender capturingMailSender() {
            return (to, subject, text) -> MAILS.add(text);
        }
    }

    private record Account(UUID id, String access, String refresh) {}

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    private final UUID shopId = UUID.randomUUID();

    @Value("${local.server.port}")
    int port;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Invitations invitations;

    private Account owner;

    @BeforeEach
    void setUp() throws Exception {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.shop_invitations");
        jdbc.update("delete from identity.accounts");
        Captured.SMS.clear();
        Captured.MAILS.clear();
        owner = signIn(OWNER_PHONE);
        jdbc.update(
                "insert into identity.shop_memberships (shop_id, account_id, role) values (?, ?, 'SHOP_OWNER')",
                shopId,
                owner.id());
        owner = refresh(owner);
    }

    @Test
    void anInvitationIsAcceptedOnceAndTheRemovedEmployeeLosesTheShop() throws Exception {
        var sent = invite(STAFF_PHONE, 3);
        assertThat(sent.statusCode()).isEqualTo(201);
        String token = tokenOf(sent);
        assertThat(jdbc.queryForObject(
                        "select token_hash = sha256(convert_to(?, 'UTF8')) from identity.shop_invitations",
                        Boolean.class,
                        token))
                .isTrue();

        var preview = post("/auth/invitations/preview", null, tokenBody(token));
        assertThat(preview.statusCode()).isEqualTo(200);
        assertThat(preview.body()).contains("Chez Awa").doesNotContain(STAFF_PHONE);

        Account other = signIn(OTHER_PHONE);
        var wrong = post("/me/invitations/accept", other, tokenBody(token));
        assertThat(wrong.statusCode()).isEqualTo(403);
        assertThat(wrong.body()).contains("invitation.wrong-account");

        Account staff = signIn(STAFF_PHONE);
        assertThat(post("/me/invitations/accept", staff, tokenBody(token)).statusCode())
                .isEqualTo(200);
        assertThat(post("/me/invitations/accept", staff, tokenBody(token)).statusCode())
                .isEqualTo(404);
        assertThat(post("/auth/invitations/preview", null, tokenBody(token)).statusCode())
                .isEqualTo(404);
        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.shop_invitations where phone is not null", Integer.class))
                .isZero();

        var team = send("GET", "/shops/" + shopId + "/team", owner, null);
        assertThat(team.body()).contains(staff.id().toString()).contains("\"invitations\":[]");

        var removed = send("DELETE", "/shops/" + shopId + "/team/members/" + staff.id(), owner, null);
        assertThat(removed.statusCode()).isEqualTo(200);
        assertThat(removed.body()).contains("\"immediate\":true");
        assertThat(redis.hasKey("auth:tokens-stale:" + staff.id())).isTrue();
        assertThat(send("DELETE", "/shops/" + shopId + "/team/members/" + staff.id(), owner, null)
                        .statusCode())
                .isEqualTo(200);
        var itself = send("DELETE", "/shops/" + shopId + "/team/members/" + owner.id(), owner, null);
        assertThat(itself.statusCode()).isEqualTo(409);
        assertThat(itself.body()).contains("team.owner");
    }

    @Test
    void thePlanCapCountsPendingInvitations() throws Exception {
        assertThat(invite(STAFF_PHONE, 1).statusCode()).isEqualTo(201);

        assertThat(invite(STAFF_PHONE, 1).body()).contains("team.already-invited");
        assertThat(invite(OTHER_PHONE, 1).body()).contains("team.limit-reached");
        assertThat(invite(OWNER_PHONE, 3).body()).contains("team.already-member");
    }

    @Test
    void aResentOrCancelledLinkNoLongerWorks() throws Exception {
        var sent = invite(STAFF_PHONE, 3);
        String first = tokenOf(sent);
        String id = json.readTree(sent.body()).get("invitationId").asString();
        String base = "/shops/" + shopId + "/team/invitations/" + id;

        var tooSoon = post(base + "/resend", owner, "");
        assertThat(tooSoon.statusCode()).isEqualTo(429);
        assertThat(tooSoon.body()).contains("team.resend-too-soon");

        jdbc.update("update identity.shop_invitations set last_sent_at = now() - interval '2 minutes'");
        var resent = post(base + "/resend", owner, "");
        assertThat(resent.statusCode()).isEqualTo(200);
        assertThat(post("/auth/invitations/preview", null, tokenBody(first)).statusCode())
                .isEqualTo(404);
        String second = tokenOf(resent);

        assertThat(send("DELETE", base, owner, null).statusCode()).isEqualTo(204);
        assertThat(post("/auth/invitations/preview", null, tokenBody(second)).statusCode())
                .isEqualTo(404);
    }

    @Test
    void anExpiredLinkIsRefusedAndFreesItsPlace() throws Exception {
        String token = tokenOf(invite(STAFF_PHONE, 1));
        jdbc.update("update identity.shop_invitations set expires_at = now() - interval '1 second'");

        Account staff = signIn(STAFF_PHONE);
        assertThat(post("/me/invitations/accept", staff, tokenBody(token)).statusCode())
                .isEqualTo(404);
        assertThat(invite(STAFF_PHONE, 1).statusCode()).isEqualTo(201);
    }

    @Test
    void closingTheShopCancelsTheInvitationsSentBeforeOnly() throws Exception {
        String token = tokenOf(invite(STAFF_PHONE, 3));
        invitations.cancelSentBefore(shopId, Instant.now().minusSeconds(60));
        assertThat(post("/auth/invitations/preview", null, tokenBody(token)).statusCode())
                .isEqualTo(200);

        Instant closedAt = Instant.now().plusSeconds(60);
        invitations.cancelSentBefore(UUID.randomUUID(), closedAt);
        invitations.cancelSentBefore(shopId, closedAt);
        invitations.cancelSentBefore(shopId, closedAt);

        Account staff = signIn(STAFF_PHONE);
        assertThat(post("/me/invitations/accept", staff, tokenBody(token)).statusCode())
                .isEqualTo(404);
        assertThat(jdbc.queryForObject("select status from identity.shop_invitations", String.class))
                .isEqualTo("CANCELLED");
        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.shop_team_events where shop_id = ? and type = 'CANCELLED'",
                        Integer.class,
                        shopId))
                .isEqualTo(1);
    }

    @Test
    void anotherShopCannotBeManagedAndTheInternalRouteWantsTheSecret() throws Exception {
        var other = send("GET", "/shops/" + UUID.randomUUID() + "/team", owner, null);
        assertThat(other.statusCode()).isEqualTo(403);

        var request = request("/internal/shops/" + shopId + "/team-invitations", owner)
                .POST(HttpRequest.BodyPublishers.ofString(inviteBody(STAFF_PHONE, 3)));
        assertThat(http.send(request.build(), HttpResponse.BodyHandlers.ofString())
                        .statusCode())
                .isEqualTo(403);
    }

    private HttpResponse<String> invite(String phone, int maxStaff) throws Exception {
        var request = request("/internal/shops/" + shopId + "/team-invitations", owner)
                .header("X-Internal-Token", "dev-seulement-a-remplacer")
                .POST(HttpRequest.BodyPublishers.ofString(inviteBody(phone, maxStaff)));
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String inviteBody(String phone, int maxStaff) {
        return "{\"phone\":\"%s\",\"displayName\":\"Moussa\",\"profile\":\"SELLER\",\"shopName\":\"Chez Awa\",\"maxStaff\":%d}"
                .formatted(phone, maxStaff);
    }

    private String tokenOf(HttpResponse<String> response) {
        String link = json.readTree(response.body()).get("link").asString();
        return link.substring(link.indexOf('#') + 1);
    }

    private static String tokenBody(String token) {
        return "{\"token\":\"" + token + "\"}";
    }

    private Account signIn(String phone) throws Exception {
        int before = Captured.SMS.size();
        assertThat(post("/auth/otp", null, "{\"phone\":\"" + phone + "\"}").statusCode())
                .isLessThan(300);
        Matcher code = CODE.matcher(new ArrayList<>(Captured.SMS).get(before));
        assertThat(code.find()).isTrue();
        var response =
                post("/auth/otp/verify", null, "{\"phone\":\"%s\",\"code\":\"%s\"}".formatted(phone, code.group(1)));
        UUID id =
                UUID.fromString(json.readTree(response.body()).get("accountId").asString());
        return read(id, response);
    }

    private Account refresh(Account account) throws Exception {
        var request = HttpRequest.newBuilder(uri("/auth/refresh"))
                .header(Csrf.HEADER, Csrf.TOKEN)
                .header("Cookie", Csrf.cookies("butiki_refresh=" + account.refresh()))
                .POST(HttpRequest.BodyPublishers.noBody());
        return read(account.id(), http.send(request.build(), HttpResponse.BodyHandlers.ofString()));
    }

    private static Account read(UUID id, HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(200);
        var cookies = response.headers().allValues("Set-Cookie").stream()
                .flatMap(c -> HttpCookie.parse(c).stream())
                .collect(Collectors.toMap(HttpCookie::getName, HttpCookie::getValue));
        return new Account(id, cookies.get("butiki_access"), cookies.get("butiki_refresh"));
    }

    /** Avec le jeton d'accès en en-tête, ou les cookies anti-CSRF quand la route est publique. */
    private HttpRequest.Builder request(String path, Account account) {
        var request = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json");
        if (account == null) {
            return request.header(Csrf.HEADER, Csrf.TOKEN).header("Cookie", Csrf.cookies());
        }
        return request.header("Authorization", "Bearer " + account.access());
    }

    private HttpResponse<String> post(String path, Account account, String body) throws Exception {
        return send("POST", path, account, body);
    }

    private HttpResponse<String> send(String method, String path, Account account, String body) throws Exception {
        var publisher = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        return http.send(
                request(path, account).method(method, publisher).build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
