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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Lecture publique pour la vitrine : sans jeton, seulement une boutique en ligne et ses produits en vente. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class PublicStorefrontTest {

    private static final String LEGAL = """
            {"sellerName":"Awa Koné","address":"Cocody Riviera 2, Abidjan","email":"awa@example.com",
             "phone":"+2250712345678","taxesIncluded":true}
            """;

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void aShopIsReadableWithoutSignInAndListsOnlyProductsOnSaleOncePublished() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "vitrine-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY"}
                """.formatted(slug), tokens.customer(account));
        UUID shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        String owner = tokens.owner(account, shopId);
        send(
                "POST",
                "/shops/" + shopId + "/products",
                "{\"name\":\"Attiéké\",\"priceAmount\":1000,\"status\":\"ACTIVE\"}",
                owner);
        send("POST", "/shops/" + shopId + "/products", "{\"name\":\"Brouillon\",\"priceAmount\":2000}", owner);

        var draft = send("GET", "/public/shops/" + slug, null, null);
        assertThat(draft.statusCode()).isEqualTo(200);
        assertThat(json.readTree(draft.body()).get("published").asBoolean()).isFalse();
        assertThat(draft.body()).doesNotContain("ownerAccountId");
        assertThat(send("GET", "/public/shops/" + slug + "/products", null, null)
                        .statusCode())
                .as("pas de catalogue avant la mise en ligne")
                .isEqualTo(404);

        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner);
        assertThat(send("POST", "/shops/" + shopId + "/publish", null, owner).statusCode())
                .isEqualTo(200);

        JsonNode shop = json.readTree(
                send("GET", "/public/shops/" + slug.toUpperCase(), null, null).body());
        assertThat(shop.get("published").asBoolean()).isTrue();
        assertThat(shop.get("sellerName").asString()).isEqualTo("Awa Koné");

        var products = send("GET", "/public/shops/" + slug + "/products", null, null);
        assertThat(products.statusCode()).isEqualTo(200);
        assertThat(products.headers().firstValue("Cache-Control"))
                .hasValueSatisfying(v -> assertThat(v).contains("max-age=60"));
        JsonNode items = json.readTree(products.body()).get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("name").asString()).isEqualTo("Attiéké");
        assertThat(items.get(0).get("inStock").asBoolean()).isFalse();
        assertThat(items.get(0).has("version")).isFalse();
    }

    @Test
    void anUnknownAddressIsNotFound() throws Exception {
        assertThat(send("GET", "/public/shops/inconnue-" + UUID.randomUUID(), null, null)
                        .statusCode())
                .isEqualTo(404);
        assertThat(send("GET", "/public/shops/inconnue/products", null, null).statusCode())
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
