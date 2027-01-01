package ci.butiki.payments.risk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.payments.TestTokens;
import ci.butiki.payments.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Du message au dossier, avec PostgreSQL réel : dédoublonnage, score, droits, aucune donnée personnelle en clair. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "butiki.payments.consumers.enabled=true")
@Import({TestcontainersConfiguration.class, TestTokens.class})
// Son consommateur ne doit pas prendre les messages des autres tests.
@DirtiesContext
class RiskFlowTest {

    private static final String PHONE = "+2250709" + (int) (Math.random() * 900000 + 100000);
    private static final String IP = "203.0.113.77";

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RiskConsumer consumer;

    @Autowired
    RiskJob job;

    @Autowired
    TestTokens.Issuer tokens;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private void deliver(UUID eventId, String type, UUID shopId, Instant at, String data) {
        String body =
                "{\"id\":\"%s\",\"type\":\"%s\",\"version\":1,\"occurredAt\":\"%s\",\"shopId\":\"%s\",\"data\":%s}"
                        .formatted(eventId, type, at, shopId, data);
        consumer.onMessage(new Message(body.getBytes(StandardCharsets.UTF_8)));
    }

    private UUID order(UUID eventId, UUID shop, String name, Instant at, String phone) {
        UUID order = UUID.randomUUID();
        deliver(
                eventId,
                "commerce.order.created",
                shop,
                at,
                ("{\"orderId\":\"%s\",\"orderNumber\":\"CA-1\",\"totalAmount\":5000,\"currency\":\"XOF\","
                                + "\"paymentMethod\":\"WAVE\",\"lines\":[],\"customer\":{\"phone\":\"%s\",\"name\":\"%s\"}}")
                        .formatted(order, phone, name));
        return order;
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    void severalSignalsOpenOneCaseAndReplayingChangesNothing() {
        Instant now = Instant.now();
        String phone = "+22507" + (int) (Math.random() * 90000000 + 10000000);
        UUID a = UUID.randomUUID();
        order(UUID.randomUUID(), UUID.randomUUID(), "Awa Koné", now.minusSeconds(300), phone);
        order(UUID.randomUUID(), UUID.randomUUID(), "Bintou Diallo", now.minusSeconds(240), phone);
        order(UUID.randomUUID(), a, "Chantal Yao", now.minusSeconds(200), phone);
        order(UUID.randomUUID(), a, "Chantal Yao", now.minusSeconds(100), phone);
        UUID lastEvent = UUID.randomUUID();
        UUID last = order(lastEvent, a, "Chantal Yao", now, phone);

        List<String> rules = jdbc.queryForList(
                "select rule from payments.risk_signals where subject_id = ? order by rule", String.class, last);
        assertThat(rules).containsExactly("NAME_VARIANCE", "PHONE_BURST", "PHONE_MULTI_SHOP");
        var kase = jdbc.queryForMap(
                "select score, level, status, shadow from payments.risk_cases where subject_id = ?", last);
        assertThat(kase)
                .containsEntry("score", 45)
                .containsEntry("level", "LOG")
                .containsEntry("status", "OPEN");
        // Mode observation par défaut : le dossier est ouvert, rien ne part.
        assertThat(kase).containsEntry("shadow", true);

        int observations = count("select count(*) from payments.risk_observations where shop_id = ?", a);
        int signals = count("select count(*) from payments.risk_signals where subject_id = ?", last);
        // Même événement livré une seconde fois.
        deliver(
                lastEvent,
                "commerce.order.created",
                a,
                now,
                ("{\"orderId\":\"%s\",\"totalAmount\":5000,\"currency\":\"XOF\",\"paymentMethod\":\"WAVE\","
                                + "\"customer\":{\"phone\":\"%s\",\"name\":\"Chantal Yao\"}}")
                        .formatted(last, phone));
        assertThat(count("select count(*) from payments.risk_observations where shop_id = ?", a))
                .isEqualTo(observations);
        assertThat(count("select count(*) from payments.risk_signals where subject_id = ?", last))
                .isEqualTo(signals);
        assertThat(count("select score from payments.risk_cases where subject_id = ?", last))
                .isEqualTo(45);
    }

    @Test
    void aSubscriptionPaymentLeavesNoTrace() {
        UUID shop = UUID.randomUUID();
        deliver(
                UUID.randomUUID(),
                "payments.payment.failed",
                shop,
                Instant.now(),
                ("{\"paymentId\":\"%s\",\"orderId\":\"%s\",\"provider\":\"WAVE\",\"reason\":\"DECLINED\","
                                + "\"purpose\":\"SUBSCRIPTION\"}")
                        .formatted(UUID.randomUUID(), UUID.randomUUID()));
        assertThat(count("select count(*) from payments.risk_observations where shop_id = ?", shop))
                .isZero();
    }

    @Test
    void anAmountMismatchIsAReviewCaseOfItsOwn() {
        UUID shop = UUID.randomUUID();
        UUID order = UUID.randomUUID();
        jdbc.update("""
                insert into payments.payments (shop_id, id, order_id, order_number, attempt, method, currency,
                    merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host,
                    reference, status, deadline_at, expires_at, paid_amount)
                values (?, ?, ?, 'CA-9', 1, 'WAVE', 'XOF', 10000, 411, 10411, 250, 150, 'x.butiki.ci', ?,
                    'AMOUNT_MISMATCH', now(), now(), 9000)
                """, shop, UUID.randomUUID(), order, "R" + order);
        job.mismatches();
        job.mismatches();
        assertThat(count(
                        "select count(*) from payments.risk_signals where subject_id = ? and rule = 'AMOUNT_MISMATCH'",
                        order))
                .isEqualTo(1);
        var details = jdbc.queryForObject(
                "select details::text from payments.risk_signals where subject_id = ?", String.class, order);
        assertThat(details).contains("9000").contains("10411");
        assertThat(jdbc.queryForObject(
                        "select level from payments.risk_cases where subject_id = ?", String.class, order))
                .isEqualTo("REVIEW");
    }

    @Test
    void theTablesHoldNoNumberNameOrAddressInTheClear() {
        UUID shop = UUID.randomUUID();
        UUID order = UUID.randomUUID();
        deliver(
                UUID.randomUUID(),
                "commerce.order.created",
                shop,
                Instant.now(),
                ("{\"orderId\":\"%s\",\"totalAmount\":5000,\"currency\":\"XOF\",\"paymentMethod\":\"WAVE\","
                                + "\"clientIpHash\":\"%s\",\"customer\":{\"phone\":\"+2250700112233\",\"name\":\"Zanzibar Quentin\"}}")
                        .formatted(order, "b".repeat(64)));
        for (String table :
                List.of("risk_observations", "risk_signals", "risk_cases", "risk_decisions", "risk_shop_stats")) {
            List<String> rows =
                    jdbc.queryForList("select to_jsonb(t)::text from payments." + table + " t", String.class);
            assertThat(String.join("\n", rows))
                    .as(table)
                    .doesNotContain("0700112233")
                    .doesNotContain("Zanzibar")
                    .doesNotContain("Quentin")
                    .doesNotContain(IP);
        }
        assertThat(count(
                        "select count(*) from payments.risk_observations where shop_id = ? and phone_hash ~ '^[0-9a-f]{64}$'",
                        shop))
                .isEqualTo(1);
    }

    @Test
    void decisionsAreAppendOnly() {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "insert into payments.risk_decisions (id, case_id, shop_id, actor_id, action, reason) values (?, ?, ?, ?, 'NOTE', 'vu')",
                id,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID());
        assertThatThrownBy(() -> jdbc.update("update payments.risk_decisions set reason = 'autre' where id = ?", id))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ajout seul");
        assertThatThrownBy(() -> jdbc.update("delete from payments.risk_decisions where id = ?", id))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ajout seul");
    }

    @Test
    void rightsOnTheAdminRoutes() throws Exception {
        UUID shop = UUID.randomUUID();
        UUID subject = UUID.randomUUID();
        UUID caseId = UUID.randomUUID();
        jdbc.update(
                "insert into payments.risk_cases (shop_id, id, subject_type, subject_id, score, level, shadow) values (?, ?, 'ORDER', ?, 85, 'REVIEW', true)",
                shop,
                caseId,
                subject);
        jdbc.update(
                "insert into payments.risk_signals (shop_id, id, subject_type, subject_id, rule, points, details, triggered_at) values (?, ?, 'ORDER', ?, 'AMOUNT_MISMATCH', 80, '{\"paidAmount\":1}'::jsonb, now())",
                shop,
                UUID.randomUUID(),
                subject);
        UUID account = UUID.randomUUID();
        String support = tokens.platform(account, "SUPPORT", true, Instant.now());
        String admin = tokens.platform(account, "ADMIN", true, Instant.now());
        String oldAdmin = tokens.platform(account, "ADMIN", true, Instant.now().minusSeconds(700));
        String noMfa = tokens.platform(account, "ADMIN", false, Instant.now());
        String buyer = tokens.customer(account);
        String path = "/admin/risk/cases/" + caseId;
        String decision = "{\"decision\":\"FALSE_POSITIVE\",\"reason\":\"Client connu\"}";

        // Lecture : SUPPORT oui, acheteur ou sans validation en deux étapes non.
        assertThat(call("GET", "/admin/risk/cases?status=OPEN&level=REVIEW", null, support)
                        .statusCode())
                .isEqualTo(200);
        assertThat(call("GET", "/admin/risk/cases?level=NONE", null, support).statusCode())
                .isEqualTo(400);
        assertThat(call("GET", "/admin/risk/cases?status=bidon", null, support).statusCode())
                .isEqualTo(400);
        JsonNode detail = body(call("GET", path, null, support));
        assertThat(detail.at("/summary/score").asInt()).isEqualTo(85);
        assertThat(detail.at("/signals/0/rule").asString()).isEqualTo("AMOUNT_MISMATCH");
        assertThat(detail.at("/signals/0/details/paidAmount").asInt()).isEqualTo(1);
        assertThat(call("GET", path, null, buyer).statusCode()).isEqualTo(403);
        assertThat(call("GET", path, null, noMfa).statusCode()).isEqualTo(403);
        assertThat(call("GET", "/admin/risk/cases/" + UUID.randomUUID(), null, support)
                        .statusCode())
                .isEqualTo(404);

        // Note : SUPPORT non, il ne modifie rien.
        assertThat(call("POST", path + "/notes", "{\"text\":\"à surveiller\"}", support)
                        .statusCode())
                .isEqualTo(403);
        assertThat(call("POST", path + "/notes", "{\"text\":\"à surveiller\"}", admin)
                        .statusCode())
                .isEqualTo(200);
        assertThat(call("POST", path + "/notes", "{\"text\":\"x\"}", admin).statusCode())
                .isEqualTo(400);

        // Décision : ADMIN, authentification récente, validation en deux étapes.
        assertThat(call("POST", path + "/decision", decision, support).statusCode())
                .isEqualTo(403);
        assertThat(call("POST", path + "/decision", decision, noMfa).statusCode())
                .isEqualTo(403);
        var stale = call("POST", path + "/decision", decision, oldAdmin);
        assertThat(stale.statusCode()).isEqualTo(403);
        assertThat(body(stale).get("code").asString()).isEqualTo("auth.reauthentication-required");
        assertThat(count("select count(*) from payments.risk_decisions where case_id = ? and action <> 'NOTE'", caseId))
                .isZero();

        assertThat(call("POST", path + "/decision", "{\"decision\":\"CONFIRMED\",\"reason\":\"\"}", admin)
                        .statusCode())
                .isEqualTo(400);
        var done = call("POST", path + "/decision", decision, admin);
        assertThat(done.statusCode()).isEqualTo(200);
        assertThat(body(done).at("/summary/status").asString()).isEqualTo("FALSE_POSITIVE");
        var row = jdbc.queryForMap(
                "select actor_id, action, reason, actor_ip_hash from payments.risk_decisions where case_id = ? and action = 'FALSE_POSITIVE'",
                caseId);
        assertThat(row).containsEntry("actor_id", account).containsEntry("reason", "Client connu");
        assertThat((byte[]) row.get("actor_ip_hash")).hasSize(32);
        // Déjà tranché.
        var again = call("POST", path + "/decision", decision, admin);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(body(again).get("code").asString()).isEqualTo("risk.case-not-open");
    }

    private HttpResponse<String> call(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .header("X-Client-Ip", IP)
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }
}
