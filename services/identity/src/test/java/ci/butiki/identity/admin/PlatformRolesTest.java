package ci.butiki.identity.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.identity.Csrf;
import ci.butiki.identity.TestcontainersConfiguration;
import ci.butiki.identity.account.Account;
import ci.butiki.identity.account.AccountRepository;
import ci.butiki.identity.account.Role;
import ci.butiki.identity.admin.AdminRejectedException.Reason;
import ci.butiki.identity.token.AccessTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Changement de rôle de plateforme par HTTP, avec PostgreSQL et Valkey réels : droits du jeton, authentification
 * récente, protection du dernier administrateur et journal en ajout seul.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"butiki.sms.provider=journal", "butiki.mail.provider=journal"})
@Import(TestcontainersConfiguration.class)
class PlatformRolesTest {

    private static final List<String> FULL = List.of("email", "otp", "mfa");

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
    PlatformRoles roles;

    private Account admin;
    private Account otherAdmin;
    private Account member;

    @BeforeEach
    void clean() {
        redis.delete(redis.keys("*"));
        jdbc.update("delete from identity.accounts");
        admin = account("admin", Role.ADMIN);
        otherAdmin = account("admin2", Role.ADMIN);
        member = account("membre", null);
    }

    private Account account(String name, Role role) {
        Account account = Account.withEmail(name + "-" + UUID.randomUUID() + "@example.com");
        account.assignPlatformRole(role);
        return accounts.save(account);
    }

    private String token(Account as, Instant authTime, List<String> amr) {
        return accessTokens
                .issue(as, UUID.randomUUID(), Optional.empty(), authTime, amr, false)
                .value();
    }

    private HttpResponse<String> put(Account target, String body, String token) throws Exception {
        return put(target.id(), body, token);
    }

    private HttpResponse<String> put(UUID target, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/admin/accounts/" + target + "/platform-role"))
                .header("Content-Type", "application/json")
                .header("Cookie", Csrf.COOKIE)
                .header(Csrf.HEADER, Csrf.TOKEN)
                .header("X-Client-Ip", "198.51.100.7")
                .PUT(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> asAdmin(Account target, String body) throws Exception {
        return put(target, body, token(admin, Instant.now(), FULL));
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }

    private Optional<Role> roleOf(Account account) {
        return accounts.findById(account.id()).orElseThrow().platformRole();
    }

    private int changesAbout(Account account) {
        return jdbc.queryForObject(
                "select count(*) from identity.platform_role_changes where account_id = ?",
                Integer.class,
                account.id());
    }

    // --- jetons ---

    @Test
    void platformRoleOnlyComesWithTheSecondFactorAndLivesFiveMinutes() throws Exception {
        var decoder = NimbusJwtDecoder.withJwkSetUri("http://localhost:" + port + "/.well-known/jwks.json")
                .build();

        var full = accessTokens.issue(admin, UUID.randomUUID(), Optional.empty(), Instant.now(), FULL, false);
        var jwt = decoder.decode(full.value());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER", "ADMIN");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(5));

        for (var token : List.of(
                accessTokens.issue(admin, UUID.randomUUID(), Optional.empty(), Instant.now(), List.of("sms"), false),
                accessTokens.issue(admin, UUID.randomUUID(), Optional.empty(), Instant.now(), List.of(), false),
                accessTokens.issue(admin, UUID.randomUUID(), Optional.empty(), Instant.now(), FULL, true))) {
            var plain = decoder.decode(token.value());
            assertThat(plain.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
            assertThat(Duration.between(plain.getIssuedAt(), plain.getExpiresAt()))
                    .isEqualTo(Duration.ofMinutes(15));
        }
    }

    // --- changement de rôle ---

    @Test
    void adminGivesARoleAndTheChangeIsJournaled() throws Exception {
        var response = asAdmin(member, "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(body(response).get("role").asString()).isEqualTo("SUPPORT");
        assertThat(body(response).get("changed").asBoolean()).isTrue();
        assertThat(roleOf(member)).contains(Role.SUPPORT);
        Map<String, Object> row = jdbc.queryForMap(
                "select actor_id, old_role, new_role, reason, ip_hash from identity.platform_role_changes"
                        + " where account_id = ?",
                member.id());
        assertThat(row.get("actor_id")).isEqualTo(admin.id());
        assertThat(row.get("old_role")).isNull();
        assertThat(row.get("new_role")).isEqualTo("SUPPORT");
        assertThat(row.get("reason")).isEqualTo("Arrivée");
        assertThat((byte[]) row.get("ip_hash")).hasSize(32);
    }

    @Test
    void roleCanBeChangedAndRemoved() throws Exception {
        assertThat(asAdmin(member, "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}")
                        .statusCode())
                .isEqualTo(200);
        assertThat(asAdmin(member, "{\"role\":\"ADMIN\",\"reason\":\"Arrivée\"}")
                        .statusCode())
                .isEqualTo(200);
        var removed = asAdmin(member, "{\"role\":null,\"reason\":\"Arrivée\"}");

        assertThat(removed.statusCode()).isEqualTo(200);
        assertThat(body(removed).get("previousRole").asString()).isEqualTo("ADMIN");
        assertThat(roleOf(member)).isEmpty();
        assertThat(jdbc.queryForList(
                        "select new_role from identity.platform_role_changes where account_id = ?"
                                + " order by created_at, id",
                        String.class,
                        member.id()))
                .containsExactly("SUPPORT", "ADMIN", null);
    }

    @Test
    void sameRoleChangesNothingAndLeavesNoTrace() throws Exception {
        var response = asAdmin(otherAdmin, "{\"role\":\"ADMIN\",\"reason\":\"Arrivée\"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(body(response).get("changed").asBoolean()).isFalse();
        assertThat(changesAbout(otherAdmin)).isZero();
    }

    @Test
    void onlyAnAdminWithTheSecondFactorMayChangeRoles() throws Exception {
        Account support = account("support", Role.SUPPORT);
        for (String token : List.of(
                token(support, Instant.now(), FULL),
                token(member, Instant.now(), FULL),
                token(admin, Instant.now(), List.of("email")))) {
            var response = put(member, "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}", token);
            assertThat(response.statusCode()).isEqualTo(403);
            assertThat(body(response).get("code").asString()).isEqualTo("auth.forbidden");
        }
        assertThat(put(member, "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}", null)
                        .statusCode())
                .isEqualTo(401);
        assertThat(roleOf(member)).isEmpty();
        assertThat(changesAbout(member)).isZero();
    }

    @Test
    void staleLoginIsAskedToReauthenticate() throws Exception {
        var response = put(
                member,
                "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}",
                token(admin, Instant.now().minusSeconds(11 * 60), FULL));

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(body(response).get("code").asString()).isEqualTo("auth.reauthentication-required");
        assertThat(roleOf(member)).isEmpty();

        var fresh = put(
                member,
                "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}",
                token(admin, Instant.now().minusSeconds(9 * 60), FULL));
        assertThat(fresh.statusCode()).isEqualTo(200);
    }

    @Test
    void nobodyChangesTheirOwnRole() throws Exception {
        var response = asAdmin(admin, "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}");

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(body(response).get("code").asString()).isEqualTo("admin.self-change");
        assertThat(roleOf(admin)).contains(Role.ADMIN);
    }

    @Test
    void theLastAdminCannotBeRemoved() throws Exception {
        // Jeton d'un administrateur retiré entre-temps : il reste valable quelques minutes.
        String staleAdmin = token(otherAdmin, Instant.now(), FULL);
        assertThat(asAdmin(otherAdmin, "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}")
                        .statusCode())
                .isEqualTo(200);

        var refused = put(admin, "{\"role\":null,\"reason\":\"Arrivée\"}", staleAdmin);

        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(body(refused).get("code").asString()).isEqualTo("admin.last-admin");
        assertThat(roleOf(admin)).contains(Role.ADMIN);
        assertThat(changesAbout(admin)).isZero();
    }

    @Test
    void twoAdminsRemovingEachOtherAtOnceLeaveOne() throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> {
                start.await();
                return attempt(admin.id(), otherAdmin.id());
            });
            var second = pool.submit(() -> {
                start.await();
                return attempt(otherAdmin.id(), admin.id());
            });
            start.countDown();
            List<Reason> refusals = new java.util.ArrayList<>();
            for (var result : List.of(first, second)) {
                try {
                    Reason refusal = result.get();
                    if (refusal != null) {
                        refusals.add(refusal);
                    }
                } catch (ExecutionException e) {
                    throw new AssertionError(e);
                }
            }
            assertThat(refusals).containsExactly(Reason.LAST_ADMIN);
        }
        assertThat(jdbc.queryForObject(
                        "select count(*) from identity.accounts where platform_role = 'ADMIN'", Integer.class))
                .isEqualTo(1);
    }

    private Reason attempt(UUID actor, UUID target) {
        try {
            roles.change(actor, target, Role.SUPPORT, "Départ", "198.51.100.7");
            return null;
        } catch (AdminRejectedException e) {
            return e.reason();
        }
    }

    @Test
    void unknownAccountAndInvalidRolesAreRefused() throws Exception {
        var unknown = put(
                UUID.randomUUID(), "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}", token(admin, Instant.now(), FULL));
        assertThat(unknown.statusCode()).isEqualTo(404);
        assertThat(body(unknown).get("code").asString()).isEqualTo("account.not-found");

        var customer = asAdmin(member, "{\"role\":\"CUSTOMER\",\"reason\":\"Arrivée\"}");
        assertThat(customer.statusCode()).isEqualTo(400);
        assertThat(body(customer).get("code").asString()).isEqualTo("role.invalid");
        assertThat(asAdmin(member, "{\"role\":\"PIRATE\",\"reason\":\"Arrivée\"}")
                        .statusCode())
                .isEqualTo(400);
        assertThat(roleOf(member)).isEmpty();
    }

    @Test
    void aReasonIsRequired() throws Exception {
        for (String body : List.of("{\"role\":\"SUPPORT\"}", "{\"role\":\"SUPPORT\",\"reason\":\" a \"}")) {
            var response = asAdmin(member, body);
            assertThat(response.statusCode()).isEqualTo(400);
            assertThat(body(response).get("code").asString()).isEqualTo("role.reason-invalid");
        }
        assertThat(roleOf(member)).isEmpty();
    }

    @Test
    void anInactiveAccountReceivesNoRole() throws Exception {
        member.suspend();
        member = accounts.save(member);

        var response = asAdmin(member, "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}");

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(body(response).get("code").asString()).isEqualTo("account.not-active");
        assertThat(roleOf(member)).isEmpty();
    }

    // --- recherche d'un compte et journal ---

    @Test
    void anAccountIsFoundByItsExactAddressOnlyAndEverySearchIsJournaled() throws Exception {
        String email = member.email().orElseThrow();

        var found = search("{\"email\":\" " + email.toUpperCase() + " \"}", admin);
        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(found.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(body(found).at("/items/0/id").asString())
                .isEqualTo(member.id().toString());

        var partial = search("{\"email\":\"" + email.substring(1) + "\"}", admin);
        assertThat(partial.statusCode()).isEqualTo(200);
        assertThat(body(partial).get("items").size()).isZero();

        var malformed = search("{\"email\":\"membre\"}", admin);
        assertThat(malformed.statusCode()).isEqualTo(400);
        assertThat(body(malformed).get("code").asString()).isEqualTo("email.invalid");

        assertThat(jdbc.queryForList(
                        "select account_id from identity.account_searches where actor_id = ? order by created_at, id",
                        UUID.class,
                        admin.id()))
                .containsExactly(member.id(), null);

        var journal = journal(admin);
        assertThat(journal.statusCode()).isEqualTo(200);
        assertThat(body(journal).at("/items/0/source").asString()).isEqualTo("ACCOUNT_SEARCH");
        assertThat(journal.body()).doesNotContain(email);
    }

    @Test
    void searchesAreLimitedPerAdministrator() throws Exception {
        for (int i = 0; i < 20; i++) {
            assertThat(search("{\"email\":\"absent@example.com\"}", admin).statusCode())
                    .isEqualTo(200);
        }

        var refused = search("{\"email\":\"absent@example.com\"}", admin);

        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(body(refused).get("code").asString()).isEqualTo("admin.search-limit");
        assertThat(refused.headers().firstValue("Retry-After")).isPresent();
        assertThat(search("{\"email\":\"absent@example.com\"}", otherAdmin).statusCode())
                .isEqualTo(200);
    }

    private HttpResponse<String> search(String body, Account as) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/admin/accounts/search"))
                .header("Content-Type", "application/json")
                .header("Cookie", Csrf.COOKIE)
                .header(Csrf.HEADER, Csrf.TOKEN)
                .header("Authorization", "Bearer " + token(as, Instant.now(), FULL))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> journal(Account as) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/admin/accounts/audit?limit=5"))
                .header("Authorization", "Bearer " + token(as, Instant.now(), FULL))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    // --- journal ---

    @Test
    void journalCanOnlyBeAppendedTo() throws Exception {
        asAdmin(member, "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}");

        assertThatThrownBy(() -> jdbc.update(
                        "update identity.platform_role_changes set new_role = 'ADMIN' where account_id = ?",
                        member.id()))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ajout seul");
        assertThatThrownBy(() ->
                        jdbc.update("delete from identity.platform_role_changes where account_id = ?", member.id()))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ajout seul");
        assertThat(changesAbout(member)).isEqualTo(1);
    }

    @Test
    void journalRowSurvivesTheAccount() throws Exception {
        asAdmin(member, "{\"role\":\"SUPPORT\",\"reason\":\"Arrivée\"}");

        jdbc.update("delete from identity.accounts where id = ?", member.id());

        assertThat(changesAbout(member)).isEqualTo(1);
    }
}
