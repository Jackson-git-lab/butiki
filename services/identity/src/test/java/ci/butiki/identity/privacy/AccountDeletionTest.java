package ci.butiki.identity.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.identity.Csrf;
import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.ShopMembership;
import ci.butiki.identity.account.ShopMembershipRepository;
import ci.butiki.identity.mail.MailSender;
import ci.butiki.identity.sms.SmsSender;
import ci.butiki.identity.token.AccessTokens;
import io.micrometer.core.instrument.MeterRegistry;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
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
import tools.jackson.databind.json.JsonMapper;

/** Suppression d'un compte : demande, annulation, réponses de Commerce, reprises après panne et double livraison. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.internal.token=secret-de-test",
            "butiki.sms.provider=test",
            "butiki.mail.provider=test",
            "butiki.privacy.deletion-enabled=true",
            "butiki.privacy.replay-enabled=true",
            "butiki.privacy.deletion-interval=1h"
        })
@Import({TestcontainersConfiguration.class, AccountDeletionTest.Captured.class})
class AccountDeletionTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Captured {
        static final List<String> MAIL = Collections.synchronizedList(new ArrayList<>());
        static final List<String> SMS = Collections.synchronizedList(new ArrayList<>());

        @Bean
        SmsSender capturingSmsSender() {
            return (phone, text) -> SMS.add(text);
        }

        @Bean
        MailSender capturingMailSender() {
            return (to, subject, text) -> MAIL.add(text);
        }
    }

    private static final Pattern TOKEN = Pattern.compile("#([A-Za-z0-9_-]{43})");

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
    ShopMembershipRepository memberships;

    @Autowired
    AccessTokens accessTokens;

    @Autowired
    AccountDeletions deletions;

    @Autowired
    MeterRegistry meters;

    private Account account;

    @BeforeEach
    void clean() {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        jdbc.update("delete from identity.privacy_requests");
        jdbc.update("delete from identity.outbox_events");
        jdbc.update("delete from identity.processed_events");
        jdbc.update("delete from identity.banned_contact_fingerprints");
        Captured.MAIL.clear();
        Captured.SMS.clear();
        Account awa = Account.withEmail("awa@example.com");
        awa.markEmailVerified(Instant.now());
        awa.changePhone("+2250701020304");
        account = accounts.save(awa);
    }

    @Test
    void everyContactIsToldAndTheLinkCancels() throws Exception {
        assertThat(request().statusCode()).isEqualTo(202);
        assertThat(Captured.MAIL).hasSize(1);
        assertThat(Captured.SMS).hasSize(1);
        assertThat(request().body()).contains("privacy.already-requested");

        Matcher link = TOKEN.matcher(Captured.MAIL.getFirst());
        assertThat(link.find()).isTrue();
        assertThat(cancelByLink(link.group(1)).statusCode()).isEqualTo(204);
        assertThat(cancelByLink(link.group(1)).statusCode()).isEqualTo(204);
        assertThat(status()).isEqualTo("CANCELLED");
        assertThat(cancelByLink("inconnu").statusCode()).isEqualTo(404);

        // Une demande annulée n'est jamais exécutée.
        due();
        deletions.advance();
        assertThat(events()).isZero();
    }

    @Test
    void theRequestCanBeWithdrawnUntilItStarts() throws Exception {
        request();
        assertThat(send("DELETE", "/me/deletion", null).statusCode()).isEqualTo(204);
        assertThat(status()).isEqualTo("CANCELLED");

        request();
        due();
        deletions.advance();
        var tooLate = send("DELETE", "/me/deletion", null);
        assertThat(tooLate.statusCode()).isEqualTo(409);
        assertThat(tooLate.body()).contains("privacy.deletion-started");
    }

    @Test
    void theTeamAccountKeepsItsRoleFirst() throws Exception {
        jdbc.update("update identity.accounts set platform_role = 'SUPPORT' where id = ?", account.id());

        var response = request();

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("privacy.platform-role");
    }

    @Test
    void nothingStartsBeforeSevenDaysAndTheSubjectIsOpenOnlyWhileRunning() throws Exception {
        request();
        UUID requestId = requestId();
        deletions.advance();
        assertThat(events()).isZero();
        assertThat(subject(requestId, "secret-de-test").statusCode()).isEqualTo(404);

        due();
        deletions.advance();

        assertThat(events()).isEqualTo(1);
        assertThat(subject(requestId, "faux").statusCode()).isEqualTo(403);
        var subject = subject(requestId, "secret-de-test");
        assertThat(subject.statusCode()).isEqualTo(200);
        // Numéro saisi, jamais vérifié : il ne sort pas.
        assertThat(subject.body()).contains("awa@example.com").doesNotContain("+2250701020304");
    }

    @Test
    void aSilentCommerceIsAskedAgainEveryDayWithANewIdentifier() throws Exception {
        start();
        deletions.advance();
        assertThat(events()).isEqualTo(1);

        jdbc.update("update identity.privacy_requests set announced_at = now() - interval '25 hours'");
        deletions.advance();

        assertThat(jdbc.queryForObject("select count(distinct id) from identity.outbox_events", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void waitingClosesTheSessionsThenDoneDeletesTheAccountOnce() throws Exception {
        UUID requestId = start();
        jdbc.update(
                "insert into identity.sessions (id, account_id, last_used_at, expires_at) values (?, ?, now(), ?)",
                UUID.randomUUID(),
                account.id(),
                Timestamp.from(Instant.now().plus(Duration.ofDays(1))));

        deletions.apply(
                UUID.randomUUID(), outcome(requestId, ErasureOutcome.Result.WAITING, "orders-in-progress", false));

        assertThat(jdbc.queryForObject("select status from identity.accounts where id = ?", String.class, account.id()))
                .isEqualTo("ERASING");
        assertThat(jdbc.queryForObject("select revoked_reason from identity.sessions", String.class))
                .isEqualTo("ACCOUNT_ERASED");
        assertThat(redis.keys("auth:revoked-session:*")).hasSize(1);

        UUID event = UUID.randomUUID();
        var done = outcome(requestId, ErasureOutcome.Result.DONE, null, false);
        deletions.apply(event, done);
        deletions.apply(event, done);
        deletions.apply(UUID.randomUUID(), done);

        assertThat(accounts.findById(account.id())).isEmpty();
        assertThat(status()).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("select count(*) from identity.banned_contact_fingerprints", Integer.class))
                .isZero();
        // La demande puis la suppression : un seul avis de fin malgré les répétitions.
        assertThat(Captured.MAIL).hasSize(2);
    }

    @Test
    void aFailureWhileDeletingLeavesEverythingToBeReplayed() throws Exception {
        UUID requestId = start();
        jdbc.execute("create function identity.refuse_delete_for_test() returns trigger language plpgsql as"
                + " $$ begin raise exception 'panne'; end $$");
        jdbc.execute("create trigger trg_refuse_delete before delete on identity.accounts for each row execute"
                + " function identity.refuse_delete_for_test()");
        UUID event = UUID.randomUUID();
        var done = outcome(requestId, ErasureOutcome.Result.DONE, null, true);
        try {
            assertThatThrownBy(() -> deletions.apply(event, done)).hasStackTraceContaining("panne");
        } finally {
            jdbc.execute("drop trigger trg_refuse_delete on identity.accounts");
            jdbc.execute("drop function identity.refuse_delete_for_test()");
        }
        assertThat(status()).isEqualTo("RUNNING");
        assertThat(jdbc.queryForObject("select count(*) from identity.processed_events", Integer.class))
                .isZero();

        deletions.apply(event, done);

        assertThat(status()).isEqualTo("COMPLETED");
        // Commerçant banni : les empreintes de l'e-mail et du numéro, jamais les contacts.
        assertThat(jdbc.queryForObject("select count(*) from identity.banned_contact_fingerprints", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void aRefusalLeavesTheAccountUsableAndANewRequestIsPossible() throws Exception {
        UUID requestId = start();

        deletions.apply(UUID.randomUUID(), outcome(requestId, ErasureOutcome.Result.REFUSED, "shop-open", false));

        assertThat(status()).isEqualTo("BLOCKED");
        var state = json.readTree(send("GET", "/me/deletion", null).body());
        assertThat(state.get("request").get("reasons").get(0).asString()).isEqualTo("shop-open");
        assertThat(request().statusCode()).isEqualTo(202);
    }

    @Test
    void aShopOpenedSinceTheAnnouncementDelaysTheDeletion() throws Exception {
        UUID requestId = start();
        memberships.save(ShopMembership.owner(UUID.randomUUID(), account.id()));

        deletions.apply(UUID.randomUUID(), outcome(requestId, ErasureOutcome.Result.DONE, null, false));

        assertThat(accounts.findById(account.id())).isPresent();
        assertThat(status()).isEqualTo("RUNNING");
    }

    @Test
    void onlyUnfinishedRequestsOlderThanTwentyDaysAreLate() throws Exception {
        request();
        assertThat(overdue()).isZero();

        jdbc.update("update identity.privacy_requests set requested_at = now() - interval '21 days'");
        assertThat(overdue()).isEqualTo(1);

        send("DELETE", "/me/deletion", null);
        assertThat(overdue()).isZero();
    }

    @Test
    void anAccountBroughtBackByARestoreIsErasedAgain() throws Exception {
        String ids = "{\"accountIds\":[\"" + account.id() + "\",\"" + UUID.randomUUID() + "\"]}";
        assertThat(replay("", ids, "faux").statusCode()).isEqualTo(403);

        var started = replay("", ids, "secret-de-test");

        assertThat(started.body()).isEqualTo("{\"started\":1,\"absent\":1,\"refused\":0}");
        assertThat(status()).isEqualTo("RUNNING");
        assertThat(events()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select status from identity.accounts where id = ?", String.class, account.id()))
                .isEqualTo("ERASING");
        assertThat(replay("/status", ids, "secret-de-test").body()).isEqualTo("{\"pending\":1,\"blocked\":0}");

        // Relancé avant la réponse de Commerce : la même demande, redite.
        replay("", ids, "secret-de-test");
        UUID requestId = requestId();
        deletions.apply(UUID.randomUUID(), outcome(requestId, ErasureOutcome.Result.DONE, null, false));

        assertThat(accounts.findById(account.id())).isEmpty();
        assertThat(replay("/status", ids, "secret-de-test").body()).isEqualTo("{\"pending\":0,\"blocked\":0}");
        // La liste copiée hors du serveur nomme le compte, sans rien d'autre.
        assertThat(jdbc.queryForList(
                        Files.readString(Path.of("../../infra/prod/effacements/identity.sql")), String.class))
                .containsExactly("compte " + account.id());
    }

    private double overdue() {
        return meters.get("butiki.identity.privacy.deletions.overdue").gauge().value();
    }

    private HttpResponse<String> replay(String suffix, String body, String secret) throws Exception {
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/internal/privacy/replay/accounts" + suffix))
                .header("X-Internal-Token", secret)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private ErasureOutcome outcome(UUID requestId, ErasureOutcome.Result result, String reason, boolean banned) {
        return new ErasureOutcome(
                requestId, account.id(), result, reason == null ? List.of() : List.of(reason), banned);
    }

    private UUID start() throws Exception {
        request();
        due();
        deletions.advance();
        return requestId();
    }

    private void due() {
        jdbc.update("update identity.privacy_requests set execute_at = now() - interval '1 minute'");
    }

    private UUID requestId() {
        return jdbc.queryForObject(
                "select id from identity.privacy_requests where status in ('REQUESTED', 'RUNNING')", UUID.class);
    }

    private String status() {
        return jdbc.queryForObject(
                "select status from identity.privacy_requests order by requested_at desc limit 1", String.class);
    }

    private int events() {
        return jdbc.queryForObject("select count(*) from identity.outbox_events", Integer.class);
    }

    private HttpResponse<String> request() throws Exception {
        return send("POST", "/me/deletion", null);
    }

    private HttpResponse<String> cancelByLink(String token) throws Exception {
        return send("POST", "/auth/deletion/cancel", "{\"token\":\"" + token + "\"}");
    }

    private HttpResponse<String> send(String method, String path, String body) throws Exception {
        String token = accessTokens
                .issue(account, UUID.randomUUID(), Optional.empty(), Instant.now())
                .value();
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Cookie", Csrf.COOKIE)
                .header(Csrf.HEADER, Csrf.TOKEN)
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (!path.startsWith("/auth/")) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> subject(UUID requestId, String secret) throws Exception {
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/internal/privacy/requests/" + requestId + "/subject"))
                .header("X-Internal-Token", secret)
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
