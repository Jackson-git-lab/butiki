package ci.butiki.payments.risk;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.payments.TestTokens;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Outils communs aux tests de la retenue : un compte de paiement, un écart de montant, les routes d'administration. */
abstract class RiskHoldSupport {

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RiskJob job;

    @Autowired
    TestTokens.Issuer tokens;

    final HttpClient http = HttpClient.newHttpClient();
    final JsonMapper json = JsonMapper.builder().build();

    void account(UUID shop) {
        jdbc.update("""
                insert into payments.merchant_accounts (shop_id, country, business_name, status, secret_key_version,
                    payout_number_enc, payout_number_hash, payout_number_masked)
                values (?, 'CI', 'Chez Awa', 'DRAFT', 1, ?, 'empreinte', '+225********04')
                """, shop, new byte[] {1});
    }

    /** Un paiement dont le montant diverge : 80 points d'un coup, donc le palier REVIEW. */
    UUID mismatch(UUID shop) {
        UUID order = UUID.randomUUID();
        jdbc.update("""
                insert into payments.payments (shop_id, id, order_id, order_number, attempt, method, currency,
                    merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host,
                    reference, status, deadline_at, expires_at, paid_amount)
                values (?, ?, ?, 'CA-9', 1, 'WAVE', 'XOF', 10000, 411, 10411, 250, 150, 'x.butiki.ci', ?,
                    'AMOUNT_MISMATCH', now(), now(), 9000)
                """, shop, UUID.randomUUID(), order, "R" + order);
        job.mismatches();
        return order;
    }

    /** Fin de la retenue du compte ; nulle sans retenue, et sans compte de paiement. */
    Instant holdUntil(UUID shop) {
        return jdbc
                .queryForList(
                        "select risk_hold_until from payments.merchant_accounts where shop_id = ?",
                        java.sql.Timestamp.class,
                        shop)
                .stream()
                .filter(java.util.Objects::nonNull)
                .map(java.sql.Timestamp::toInstant)
                .findFirst()
                .orElse(null);
    }

    UUID caseOf(UUID order) {
        return jdbc.queryForObject("select id from payments.risk_cases where subject_id = ?", UUID.class, order);
    }

    List<String> flagged(UUID shop) {
        return jdbc.queryForList(
                "select payload::text from payments.outbox_events where shop_id = ? and type = 'payments.risk.flagged'",
                String.class,
                shop);
    }

    int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    /** Le contrat JSON liste exactement les champs que le moteur publie. */
    void assertListedInContract(JsonNode data) {
        try {
            JsonNode schema = json.readTree(
                    Files.readString(Path.of("..", "..", "contracts", "events", "payments.risk.flagged.v1.json")));
            assertThat(schema.get("required").valueStream().map(JsonNode::asString))
                    .allMatch(name -> data.has(name));
            assertThat(schema.get("properties").propertyNames()).containsAll(data.propertyNames());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    HttpResponse<String> call(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }
}
