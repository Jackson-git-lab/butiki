package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Signalement depuis la vitrine, file de l'administration, retrait d'un produit puis rétablissement. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class ProductModerationFlowTest {

    private static final String LEGAL = """
            {"sellerName":"Awa Koné","address":"Cocody Riviera 2, Abidjan","email":"awa@example.com",
             "phone":"+2250712345678","taxesIncluded":true}
            """;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transactions;

    @MockitoBean
    ShopOwners owners;

    @Test
    void aReportedProductIsRemovedThenRestored() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "signal-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        UUID shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        String owner = tokens.owner(account, shopId);
        expect(200, send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner));
        TestSubscriptions.activate(jdbc, shopId);
        var added = send(
                "POST",
                "/shops/" + shopId + "/products",
                "{\"name\":\"Pistolets à eau\",\"priceAmount\":1000,\"status\":\"ACTIVE\"}",
                owner);
        expect(201, added);
        String productId = json.readTree(added.body()).get("id").asString();
        expect(200, send("POST", "/shops/" + shopId + "/publish", null, owner));
        String product = "/shops/" + shopId + "/products/" + productId;
        String admin = tokens.platform(UUID.randomUUID(), "ADMIN", true, Instant.now());

        // Le mot ouvre un signalement, sans bloquer la vente.
        assertThat(send("GET", "/public/shops/" + slug + "/products/" + productId, null, null)
                        .statusCode())
                .isEqualTo(200);
        String report = "{\"productId\":\"" + productId + "\",\"reason\":\"DANGEROUS\",\"comment\":\"À vérifier\"}";
        for (String body : new String[] {report, report, "{\"reason\":\"FRAUD\"}"}) {
            assertThat(send("POST", "/public/shops/" + slug + "/reports", body, null)
                            .statusCode())
                    .isEqualTo(202);
        }
        assertThat(send("POST", "/public/shops/inconnue/reports", report, null).statusCode())
                .isEqualTo(202);

        JsonNode queue = reportsOf(shopId, "OPEN", admin);
        assertThat(queue.size()).as("automatique, produit, boutique").isEqualTo(3);
        String customerReport = null;
        for (JsonNode item : queue) {
            if (item.get("source").asString().equals("CUSTOMER")
                    && !item.get("productId").isNull()) {
                customerReport = item.get("id").asString();
            }
        }

        var decided = send(
                "POST",
                "/admin/reports/" + customerReport + "/decision",
                "{\"decision\":\"UPHOLD\",\"reason\":\"Objet interdit\"}",
                admin);
        expect(200, decided);
        assertThat(reportsOf(shopId, "UPHELD", admin).size()).isEqualTo(2);
        assertThat(send("GET", "/public/shops/" + slug + "/products/" + productId, null, null)
                        .statusCode())
                .isEqualTo(404);

        var read = send("GET", product, null, owner);
        expect(200, read);
        JsonNode seen = json.readTree(read.body());
        assertThat(seen.get("moderationStatus").asString()).isEqualTo("REMOVED");
        assertThat(seen.get("moderationReason").asString()).isEqualTo("Objet interdit");
        assertThat(seen.get("status").asString()).isEqualTo("DRAFT");
        var republish = send("PUT", product, "{\"name\":\"Jouet\",\"priceAmount\":1000,\"status\":\"ACTIVE\"}", owner);
        assertThat(republish.statusCode()).isEqualTo(409);
        assertThat(republish.body()).contains("product.removed");

        assertThat(send(
                                "POST",
                                "/admin/reports/products/" + shopId + "/" + productId + "/restore",
                                "{\"reason\":\"Jouet vérifié\"}",
                                admin)
                        .statusCode())
                .isEqualTo(204);
        assertThat(send("PUT", product, "{\"name\":\"Jouet\",\"priceAmount\":1000,\"status\":\"ACTIVE\"}", owner)
                        .statusCode())
                .isEqualTo(200);

        var erased = send(
                "POST", "/admin/reports/" + customerReport + "/erasure", "{\"reason\":\"Demande par e-mail\"}", admin);
        expect(200, erased);
        assertThat(erased.body()).doesNotContain("À vérifier");
        List<String> journal = ShopContext.run(
                shopId,
                () -> transactions.execute(tx -> jdbc.queryForList(
                        "select action from catalog.product_moderation_log order by created_at", String.class)));
        assertThat(journal).containsExactly("UPHOLD", "RESTORE", "ERASE");
    }

    private static void expect(int status, HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
    }

    private JsonNode reportsOf(UUID shopId, String status, String token) throws Exception {
        var response = send("GET", "/admin/reports?status=" + status + "&limit=100", null, token);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
        var mine = json.createArrayNode();
        json.readTree(response.body()).get("items").forEach(item -> {
            if (item.get("shopId").asString().equals(shopId.toString())) {
                mine.add(item);
            }
        });
        return mine;
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
