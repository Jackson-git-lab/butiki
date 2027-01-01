package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Offres et tarifs par HTTP, sur PostgreSQL : premier prix, préavis, mise en vente et journal en ajout seul. Avec une
 * offre propre au test : les prix ne s'effacent pas et les autres tests lisent ceux des vraies offres.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class AdminPlansFlowTest {

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void aPriceIsAnnouncedAndEveryChangeIsLogged() throws Exception {
        String code = "TEST_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        jdbc.update(
                "insert into subscriptions.plans (code, name, max_products, period_months, active)"
                        + " values (?, 'Essai', 10, 1, false)",
                code);
        UUID agent = UUID.randomUUID();
        String admin = tokens.platform(agent, "ADMIN", true, Instant.now());
        String prices = "/admin/plans/" + code + "/prices";
        String availability = "/admin/plans/" + code + "/availability";

        assertThat(call("PUT", availability, "{\"active\":true,\"reason\":\"ouverture\"}", admin)
                        .body())
                .contains("plans.no-price");
        var first = call("POST", prices, "{\"currency\":\"XOF\",\"amount\":1000,\"reason\":\"ouverture\"}", admin);
        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        assertThat(first.headers().firstValue("Cache-Control")).hasValue("no-store");

        assertThat(call("POST", prices, price(Instant.now().plus(Duration.ofDays(29))), admin)
                        .body())
                .contains("plans.notice-too-short");
        Instant from = Instant.now().plus(Duration.ofDays(31));
        var second = call("POST", prices, price(from), admin);
        assertThat(second.statusCode()).as(second.body()).isEqualTo(200);
        assertThat(call("POST", prices, price(from), admin).body()).contains("plans.price-exists");
        JsonNode plan = json.readTree(second.body());
        assertThat(plan.get("prices").size()).isEqualTo(2);
        assertThat(plan.get("prices").get(0).get("upcoming").asBoolean()).isFalse();
        assertThat(plan.get("prices").get(1).get("upcoming").asBoolean()).isTrue();

        assertThat(call("PUT", availability, "{\"active\":true,\"reason\":\"ouverture\"}", admin)
                        .statusCode())
                .isEqualTo(200);
        assertThat(call("PUT", availability, "{\"active\":false,\"reason\":\"retrait\"}", admin)
                        .statusCode())
                .isEqualTo(200);
        assertThat(jdbc.queryForList(
                        "select action from subscriptions.plan_changes where plan_code = ? and actor_account_id = ?"
                                + " order by created_at, id",
                        String.class,
                        code,
                        agent))
                .containsExactly("PRICE_ADDED", "PRICE_ADDED", "ACTIVATED", "DEACTIVATED");
        assertThatThrownBy(() -> jdbc.update("delete from subscriptions.plan_changes where plan_code = ?", code))
                .isInstanceOf(DataAccessException.class);

        var listed = call("GET", "/admin/plans", null, tokens.platform(agent, "SUPPORT", true, Instant.now()));
        assertThat(listed.statusCode()).isEqualTo(200);
        assertThat(listed.body()).contains(code);
        assertThat(call(
                                "POST",
                                prices,
                                price(from),
                                tokens.platform(
                                        agent, "ADMIN", true, Instant.now().minus(Duration.ofHours(1))))
                        .body())
                .contains("auth.reauthentication-required");
    }

    private static String price(Instant from) {
        return "{\"currency\":\"XOF\",\"amount\":2000,\"validFrom\":\"" + from + "\",\"reason\":\"hausse\"}";
    }

    private HttpResponse<String> call(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
