package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopOwners;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Informations légales, publication et dépublication, par HTTP avec PostgreSQL réel. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class ShopPublicationTest {

    private static final String LEGAL = """
            {"sellerName":"Awa Koné","address":"Cocody Riviera 2, Abidjan","email":"awa@example.com",
             "phone":"+2250712345678","rccm":"CI-ABJ-2024-B-12345","taxesIncluded":true}
            """;

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private final UUID account = UUID.randomUUID();
    private UUID shopId;
    private String owner;

    @BeforeEach
    void createShop() throws Exception {
        String slug = "boutique-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY"}
                """.formatted(slug), tokens.customer(account));
        assertThat(created.statusCode()).isEqualTo(201);
        shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        owner = tokens.owner(account, shopId);
    }

    @Test
    void publishingWaitsForTheLegalInformation() throws Exception {
        assertThat(send("GET", "/shops/" + shopId + "/legal", null, owner).statusCode())
                .isEqualTo(204);

        var refused = send("POST", "/shops/" + shopId + "/publish", null, owner);
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("\"code\":\"shop.legal-incomplete\"");

        var saved = send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner);
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(json.readTree(saved.body()).get("legalComplete").asBoolean()).isTrue();
        JsonNode legal = json.readTree(
                send("GET", "/shops/" + shopId + "/legal", null, owner).body());
        assertThat(legal.get("rccm").asString()).isEqualTo("CI-ABJ-2024-B-12345");

        var published = json.readTree(
                send("POST", "/shops/" + shopId + "/publish", null, owner).body());
        assertThat(published.get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(published.get("publishedAt").isNull()).isFalse();

        var unpublished = json.readTree(
                send("POST", "/shops/" + shopId + "/unpublish", null, owner).body());
        assertThat(unpublished.get("status").asString()).isEqualTo("DRAFT");
    }

    @Test
    void invalidLegalInformationListsTheFields() throws Exception {
        var response = send("PUT", "/shops/" + shopId + "/legal", """
                {"sellerName":"Awa Koné","address":"","email":"awa@example","phone":"+2250712345678"}
                """, owner);

        assertThat(response.statusCode()).isEqualTo(400);
        JsonNode problem = json.readTree(response.body());
        assertThat(problem.get("code").asString()).isEqualTo("legal.invalid");
        assertThat(problem.get("fields").toString()).isEqualTo("[\"address\",\"email\"]");
    }

    @Test
    void onlyTheOwnerOfThisShopMayPublish() throws Exception {
        String otherShopOwner = tokens.owner(UUID.randomUUID(), UUID.randomUUID());

        assertThat(send("PUT", "/shops/" + shopId + "/legal", LEGAL, otherShopOwner)
                        .statusCode())
                .isEqualTo(403);
        assertThat(send("POST", "/shops/" + shopId + "/publish", null, tokens.customer(account))
                        .statusCode())
                .isEqualTo(403);
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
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
