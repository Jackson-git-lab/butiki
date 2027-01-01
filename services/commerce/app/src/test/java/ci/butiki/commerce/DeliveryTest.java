package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopOwners;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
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

/** Livraison par HTTP, avec PostgreSQL réel : zones, communes uniques, options, frais au panier, isolation. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class DeliveryTest {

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
    void zonesOptionsAndCartFees() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "livraison-" + UUID.randomUUID().toString().substring(0, 8);
        UUID shopId =
                UUID.fromString(json.readTree(send("POST", "/shops", """
                                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                                """.formatted(slug), tokens.customer(account))
                                .body())
                        .get("id")
                        .asString());
        String owner = tokens.owner(account, shopId);
        String base = "/shops/" + shopId + "/delivery";

        JsonNode initial = json.readTree(send("GET", base, null, owner).body());
        assertThat(initial.get("pickup").asBoolean()).isTrue();
        assertThat(initial.get("cashOnDelivery").asBoolean()).isFalse();
        assertThat(initial.get("zones")).isEmpty();

        var south = send("POST", base + "/zones", """
                {"name":"Abidjan sud","areas":["Koumassi","Port-Bouët"],"feeAmount":1500,"delay":"24 h"}
                """, owner);
        assertThat(south.statusCode()).isEqualTo(201);
        String southId = json.readTree(south.body()).get("id").asString();

        var taken = send("POST", base + "/zones", """
                {"name":"Est","areas":["port bouet","Bingerville"],"feeAmount":2000,"delay":"48 h"}
                """, owner);
        assertThat(taken.statusCode()).isEqualTo(409);
        assertThat(taken.body()).contains("\"code\":\"delivery.area-taken\"").contains("port bouet");

        // Réordonner les communes de la zone : la contrainte d'unicité n'est vérifiée qu'au commit.
        var reordered = send("PUT", base + "/zones/" + southId, """
                {"name":"Abidjan sud","areas":["Port-Bouët","Koumassi"],"feeAmount":2000,"delay":"24 h"}
                """, owner);
        assertThat(reordered.statusCode()).isEqualTo(200);

        var options = send("PUT", base + "/options", """
                {"pickup":false,"cashOnDelivery":true,"freeShippingFromAmount":30000}
                """, owner);
        assertThat(json.readTree(options.body()).get("cashOnDelivery").asBoolean())
                .isTrue();

        // Une autre boutique ne voit pas ces zones.
        UUID other = UUID.randomUUID();
        var foreign = send("GET", "/shops/" + other + "/delivery", null, tokens.owner(account, other));
        assertThat(json.readTree(foreign.body()).get("zones")).isEmpty();
        String foreignZone = "/shops/" + other + "/delivery/zones/" + southId;
        assertThat(send("PUT", foreignZone, """
                        {"name":"Intrus","areas":["Cocody"],"feeAmount":1,"delay":"1 h"}
                        """, tokens.owner(account, other)).statusCode())
                .isEqualTo(404);
        assertThat(send("DELETE", foreignZone, null, tokens.owner(account, other))
                        .statusCode())
                .isEqualTo(404);

        JsonNode product = json.readTree(send(
                        "POST",
                        "/shops/" + shopId + "/products",
                        "{\"name\":\"Attiéké\",\"priceAmount\":1000,\"status\":\"ACTIVE\",\"stockQuantity\":50}",
                        owner)
                .body());
        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner);
        TestSubscriptions.activate(jdbc, shopId);
        send("POST", "/shops/" + shopId + "/publish", null, owner);

        JsonNode published = json.readTree(
                send("GET", "/public/shops/" + slug + "/delivery", null, null).body());
        assertThat(published.get("zones").get(0).get("areas").get(0).asString()).isEqualTo("Port-Bouët");

        String cart = "/public/shops/" + slug + "/carts/" + UUID.randomUUID();
        String line = "{\"lines\":[{\"productId\":\"%s\",\"quantity\":%d}]}";
        String area = "?area=" + URLEncoder.encode("port-bouet", StandardCharsets.UTF_8);
        JsonNode small = json.readTree(
                send("PUT", cart + area, line.formatted(product.get("id").asString(), 2), null)
                        .body());
        assertThat(small.get("delivery").get("feeAmount").asLong()).isEqualTo(2000);
        assertThat(small.get("payableAmount").asLong()).isEqualTo(4000);

        JsonNode large = json.readTree(
                send("PUT", cart + area, line.formatted(product.get("id").asString(), 30), null)
                        .body());
        assertThat(large.get("delivery").get("free").asBoolean()).isTrue();
        assertThat(large.get("payableAmount").asLong()).isEqualTo(30_000);

        assertThat(send("GET", cart + "?area=Yopougon", null, null).body()).contains("delivery.unknown-area");
        assertThat(send("GET", cart + "?pickup=true", null, null).body()).contains("delivery.pickup-unavailable");

        assertThat(send("DELETE", base + "/zones/" + southId, null, owner).statusCode())
                .isEqualTo(204);
        assertThat(send("DELETE", base + "/zones/" + southId, null, owner).statusCode())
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
