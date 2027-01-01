package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopRepository;
import ci.butiki.commerce.tenancy.Country;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Catalogue par HTTP, avec PostgreSQL réel : variantes, recherche, catégories, outbox, isolation. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "butiki.catalog.max-products=3")
@Import({TestcontainersConfiguration.class, TestTokens.class})
class CatalogTest {

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private final UUID shopId = UUID.randomUUID();

    @Autowired
    ShopRepository shops;

    @BeforeEach
    void createShop() {
        TestShops.create(shops, shopId, Country.CI);
    }

    private String token() {
        return tokens.owner(UUID.randomUUID(), shopId);
    }

    @Test
    void productWithVariantsCategoryAndEvent() throws Exception {
        String token = token();
        JsonNode category = body(send("POST", "/categories", "{\"name\":\"Robes\"}", token, shopId));
        String categoryId = category.get("id").asString();

        var created = send("POST", "/products", """
                {"name":"Robe en wax","priceAmount":15000,"compareAtAmount":18000,"status":"ACTIVE",
                 "categoryId":"%s","attributes":{"Matière":"Wax"},"lowStockThreshold":2,
                 "variants":[{"options":{"Taille":"M"},"stockQuantity":1},{"options":{"Taille":"L"},"stockQuantity":3}]}
                """.formatted(categoryId), token, shopId);
        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode product = body(created);
        String productId = product.get("id").asString();
        assertThat(product.get("stockQuantity").asInt()).isEqualTo(4);
        assertThat(product.get("variants")).hasSize(2);
        assertThat(product.get("currency").asString()).isEqualTo("XOF");

        JsonNode page = body(send("GET", "/products?q=WAX", null, token, shopId));
        assertThat(page.get("totalItems").asInt()).isEqualTo(1);
        assertThat(body(send("GET", "/products?q=pagne", null, token, shopId))
                        .get("totalItems")
                        .asInt())
                .isZero();

        var stale = send("PUT", "/products/" + productId, """
                {"name":"Robe en wax","priceAmount":14000,"version":99}
                """, token, shopId);
        assertThat(stale.statusCode()).isEqualTo(409);
        assertThat(stale.body()).contains("\"code\":\"product.conflict\"");

        long version = product.get("version").asLong();
        var updated = body(send(
                "PUT",
                "/products/" + productId,
                """
                {"name":"Robe en wax","priceAmount":14000,"status":"ACTIVE","categoryId":"%s",
                 "variants":[{"id":"%s","options":{"Taille":"M"},"stockQuantity":5}],"version":%d}
                """.formatted(
                        categoryId, product.get("variants").get(0).get("id").asString(), version),
                token,
                shopId));
        assertThat(updated.get("priceAmount").asLong()).isEqualTo(14000);
        assertThat(updated.get("variants").get(0).get("id").asString())
                .isEqualTo(product.get("variants").get(0).get("id").asString());

        assertThat(send("DELETE", "/categories/" + categoryId, null, token, shopId)
                        .statusCode())
                .isEqualTo(204);
        assertThat(body(send("GET", "/products/" + productId, null, token, shopId))
                        .get("categoryId")
                        .isNull())
                .as("le produit reste, sans catégorie")
                .isTrue();

        assertThat(send("DELETE", "/products/" + productId, null, token, shopId).statusCode())
                .isEqualTo(204);
        assertThat(body(send("GET", "/products", null, token, shopId))
                        .get("totalItems")
                        .asInt())
                .isZero();

        assertThat(jdbc.queryForList(
                        "select payload->>'change' from catalog.outbox_events where shop_id = ? order by occurred_at",
                        String.class,
                        shopId))
                .containsExactlyInAnyOrder("CREATED", "UPDATED", "ARCHIVED");
    }

    @Test
    void quotaAndValidation() throws Exception {
        String token = token();
        for (int i = 0; i < 3; i++) {
            assertThat(send("POST", "/products", "{\"name\":\"Produit " + i + "\",\"priceAmount\":1000}", token, shopId)
                            .statusCode())
                    .isEqualTo(201);
        }
        var refused = send("POST", "/products", "{\"name\":\"De trop\",\"priceAmount\":1000}", token, shopId);
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("\"code\":\"catalog.quota-reached\"");

        var invalid = send("POST", "/products", "{\"name\":\"R\",\"priceAmount\":0}", token, shopId);
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(body(invalid).get("fields").toString()).isEqualTo("[\"name\",\"priceAmount\"]");
    }

    @Test
    void anotherShopSeesNothing() throws Exception {
        String token = token();
        String productId = body(send("POST", "/products", "{\"name\":\"Robe\",\"priceAmount\":1000}", token, shopId))
                .get("id")
                .asString();
        String categoryId = body(send("POST", "/categories", "{\"name\":\"Robes\"}", token, shopId))
                .get("id")
                .asString();
        UUID otherShop = UUID.randomUUID();
        TestShops.create(shops, otherShop, Country.CI);
        String otherToken = tokens.owner(UUID.randomUUID(), otherShop);

        assertThat(send("GET", "/products/" + productId, null, otherToken, otherShop)
                        .statusCode())
                .isEqualTo(404);
        assertThat(send("GET", "/products/" + productId, null, otherToken, shopId)
                        .statusCode())
                .as("jeton d'une autre boutique")
                .isEqualTo(403);

        // Sur sa propre boutique avec les identifiants d'une autre : introuvables, jamais modifiés ni rattachés.
        assertThat(send(
                                "PUT",
                                "/products/" + productId,
                                "{\"name\":\"Intrus\",\"priceAmount\":1000}",
                                otherToken,
                                otherShop)
                        .statusCode())
                .isEqualTo(404);
        assertThat(send("DELETE", "/products/" + productId, null, otherToken, otherShop)
                        .statusCode())
                .isEqualTo(404);
        assertThat(send("DELETE", "/categories/" + categoryId, null, otherToken, otherShop)
                        .statusCode())
                .isEqualTo(404);
        var borrowed = send(
                "POST",
                "/products",
                "{\"name\":\"Intrus\",\"priceAmount\":1000,\"categoryId\":\"%s\"}".formatted(categoryId),
                otherToken,
                otherShop);
        assertThat(borrowed.statusCode()).isEqualTo(400);
        assertThat(borrowed.body()).contains("\"code\":\"category.unknown\"");
        JsonNode untouched = body(send("GET", "/products/" + productId, null, token, shopId));
        assertThat(untouched.get("name").asString()).isEqualTo("Robe");
        assertThat(untouched.get("status").asString()).isEqualTo("DRAFT");
        assertThat(body(send("GET", "/categories", null, token, shopId))).hasSize(1);
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }

    private HttpResponse<String> send(String method, String path, String body, String token, UUID shop)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/shops/" + shop + path))
                .header("Authorization", "Bearer " + token)
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
