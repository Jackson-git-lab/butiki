package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopOwners;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Panier d'invité : gardé dans Valkey, recalculé avec le catalogue, revérifié avant la commande. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class PublicCartTest {

    private static final String LEGAL = """
            {"sellerName":"Awa Koné","address":"Cocody Riviera 2, Abidjan","email":"awa@example.com",
             "phone":"+2250712345678","taxesIncluded":true}
            """;

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void theCartIsKeptRepricedAndCheckedAgainstStockBeforeOrdering() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "panier-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account));
        UUID shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        String owner = tokens.owner(account, shopId);
        JsonNode product = json.readTree(send(
                        "POST",
                        "/shops/" + shopId + "/products",
                        "{\"name\":\"Attiéké\",\"priceAmount\":1000,\"status\":\"ACTIVE\",\"stockQuantity\":2}",
                        owner)
                .body());
        String productId = product.get("id").asString();
        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner);
        TestSubscriptions.activate(jdbc, shopId);
        send("POST", "/shops/" + shopId + "/publish", null, owner);
        String cart = "/public/shops/" + slug + "/carts/" + UUID.randomUUID();

        var saved = send("PUT", cart, """
                {"lines":[{"productId":"%s","quantity":2,"seenPriceAmount":1000}]}
                """.formatted(productId), null);
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(saved.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(json.readTree(saved.body()).get("totalAmount").asLong()).isEqualTo(2000);

        JsonNode kept = json.readTree(send("GET", cart, null, null).body());
        assertThat(kept.get("lines").get(0).get("name").asString()).isEqualTo("Attiéké");
        assertThat(send("POST", cart + "/validate", null, null).statusCode()).isEqualTo(200);

        // Le commerçant change le prix et vend une partie du stock entre-temps.
        send(
                "PUT",
                "/shops/" + shopId + "/products/" + productId,
                """
                {"name":"Attiéké","priceAmount":1200,"status":"ACTIVE","stockQuantity":1,"version":%d}
                """.formatted(product.get("version").asLong()),
                owner);

        var refused = send("POST", cart + "/validate", null, null);
        assertThat(refused.statusCode()).isEqualTo(409);
        JsonNode line = json.readTree(refused.body()).get("lines").get(0);
        assertThat(line.get("status").asString()).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(line.get("available").asInt()).isEqualTo(1);
        assertThat(line.get("unitPriceAmount").asLong()).isEqualTo(1200);

        send("PUT", cart, """
                {"lines":[{"productId":"%s","quantity":1,"seenPriceAmount":1000}]}
                """.formatted(productId), null);
        JsonNode changed =
                json.readTree(send("POST", cart + "/validate", null, null).body());
        assertThat(changed.get("lines").get(0).get("status").asString()).isEqualTo("PRICE_CHANGED");

        send("PUT", cart, """
                {"lines":[{"productId":"%s","quantity":1,"seenPriceAmount":1200}]}
                """.formatted(productId), null);
        assertThat(send("POST", cart + "/validate", null, null).statusCode()).isEqualTo(200);

        String other = "/public/shops/" + slug + "/carts/" + UUID.randomUUID();
        JsonNode unknown = json.readTree(
                send("PUT", other, """
                        {"lines":[{"productId":"%s","quantity":1}]}
                        """.formatted(UUID.randomUUID()), null).body());
        assertThat(unknown.get("lines").get(0).get("status").asString()).isEqualTo("UNAVAILABLE");
        assertThat(json.readTree(send("GET", other, null, null).body()).get("lines"))
                .isEmpty();

        assertThat(send("GET", "/public/shops/inconnue/carts/" + UUID.randomUUID(), null, null)
                        .statusCode())
                .isEqualTo(404);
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
