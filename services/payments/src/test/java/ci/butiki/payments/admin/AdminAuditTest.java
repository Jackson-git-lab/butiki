package ci.butiki.payments.admin;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.payments.TestTokens;
import ci.butiki.payments.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Le journal de Paiements, avec PostgreSQL réel : les deux sources, la suite et les droits. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class AdminAuditTest {

    // Loin dans le futur : la base est partagée, ces lignes restent en tête du journal.
    private static final Instant BASE = Instant.parse("2090-01-01T00:00:00Z");

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TestTokens.Issuer tokens;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void mergesBothJournalsAndContinuesWhereItStopped() throws Exception {
        UUID actor = UUID.randomUUID();
        UUID note = UUID.randomUUID();
        jdbc.update(
                "insert into payments.risk_decisions (id, case_id, shop_id, actor_id, action, reason, created_at)"
                        + " values (?, ?, ?, ?, 'NOTE', 'Vérifié', ?)",
                note,
                UUID.randomUUID(),
                UUID.randomUUID(),
                actor,
                Timestamp.from(BASE));
        jdbc.update(
                "insert into payments.transfer_reviews (id, kind, target_id, decision, reason, actor_id, created_at)"
                        + " values (?, 'PLATFORM_PAYOUT', ?, 'RETRY', 'Relance', ?, ?)",
                UUID.randomUUID(),
                UUID.randomUUID(),
                actor,
                Timestamp.from(BASE.plusSeconds(1)));

        JsonNode first = read("?limit=1");
        assertThat(first.at("/items/0/action").asString()).isEqualTo("PLATFORM_PAYOUT_RETRY");
        assertThat(first.at("/items/0/actor").asString()).isEqualTo(actor.toString());
        assertThat(first.get("hasMore").asBoolean()).isTrue();

        JsonNode next = read("?limit=1&before=" + first.at("/items/0/at").asString() + "&beforeId="
                + first.at("/items/0/id").asString());
        assertThat(next.at("/items/0/id").asString()).isEqualTo(note.toString());
        assertThat(next.at("/items/0/source").asString()).isEqualTo("RISK");
    }

    @Test
    void onlyAnAdministratorReadsIt() throws Exception {
        String support = tokens.platform(UUID.randomUUID(), "SUPPORT", true, Instant.now());

        assertThat(call("", support).statusCode()).isEqualTo(403);
    }

    private JsonNode read(String query) throws Exception {
        var response = call(query, tokens.platform(UUID.randomUUID(), "ADMIN", true, Instant.now()));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        return json.readTree(response.body());
    }

    private HttpResponse<String> call(String query, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/admin/payments/audit" + query))
                .header("Authorization", "Bearer " + token)
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
