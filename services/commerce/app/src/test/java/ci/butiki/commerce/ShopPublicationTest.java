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
import org.springframework.jdbc.core.JdbcTemplate;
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

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private final UUID account = UUID.randomUUID();
    private UUID shopId;
    private String owner;
    private String slug;

    @BeforeEach
    void createShop() throws Exception {
        slug = "boutique-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account));
        assertThat(created.statusCode()).isEqualTo(201);
        shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        owner = tokens.owner(account, shopId);
    }

    private int certificate(String domain) throws Exception {
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/internal/certificates?domain=" + domain))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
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

        var needsSubscription = send("POST", "/shops/" + shopId + "/publish", null, owner);
        assertThat(needsSubscription.statusCode()).isEqualTo(409);
        assertThat(needsSubscription.body()).contains("\"code\":\"shop.subscription-required\"");

        TestSubscriptions.activate(jdbc, shopId);
        assertThat(certificate(slug + ".butiki.ci")).as("brouillon").isEqualTo(404);

        var published = json.readTree(
                send("POST", "/shops/" + shopId + "/publish", null, owner).body());
        assertThat(published.get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(published.get("publishedAt").isNull()).isFalse();
        assertThat(certificate(slug + ".butiki.ci")).as("publiée, sans jeton").isEqualTo(200);
        assertThat(certificate("inconnue.butiki.ci")).isEqualTo(404);

        var unpublished = json.readTree(
                send("POST", "/shops/" + shopId + "/unpublish", null, owner).body());
        assertThat(unpublished.get("status").asString()).isEqualTo("DRAFT");
        assertThat(certificate(slug + ".butiki.ci")).as("dépubliée").isEqualTo(404);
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

    @Test
    void appearanceIsSavedWithANewRevision() throws Exception {
        // Lue une première fois : la configuration de la boutique est maintenant en cache.
        assertThat(json.readTree(send("GET", "/shops/" + shopId, null, owner).body())
                        .get("template")
                        .asString())
                .isEqualTo("GROCERY");

        var saved = send("PUT", "/shops/" + shopId + "/theme", """
                {"template": "FASHION", "country": "UG", "theme": {"primaryColor": "#0F766E", "tagline": "Pagnes faits main",
                 "contact": {"phone": "+225 07 12 34 56 78", "address": "Cocody"}}}
                """, owner);
        assertThat(saved.statusCode()).isEqualTo(200);
        JsonNode shop = json.readTree(saved.body());
        assertThat(shop.get("template").asString()).isEqualTo("FASHION");
        assertThat(shop.get("country").asString()).as("le pays ne change pas").isEqualTo("CI");
        assertThat(shop.get("theme").get("revision").asInt()).isEqualTo(2);
        assertThat(shop.get("theme").get("primaryColor").asString()).isEqualTo("#0f766e");
        JsonNode reread =
                json.readTree(send("GET", "/shops/" + shopId, null, owner).body());
        assertThat(reread.get("template").asString())
                .as("le cache a été vidé après le changement")
                .isEqualTo("FASHION");

        var refused = send("PUT", "/shops/" + shopId + "/theme", """
                {"theme": {"primaryColor": "#0f766e", "logoUrl": "javascript:alert(1)"}}
                """, owner);
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(json.readTree(refused.body()).get("fields").toString()).isEqualTo("[\"logoUrl\"]");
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
