package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.shop.ShopRejectedException;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** POST /shops et GET /shops/slug-available, par HTTP, avec PostgreSQL réel et Identité simulée. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class ShopCreationTest {

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private final UUID account = UUID.randomUUID();

    @Test
    void theCreatorGetsTheShopAndBecomesItsOwner() throws Exception {
        String slug = newSlug();

        HttpResponse<String> created = create(slug, "Chez Awa");

        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode shop = json.readTree(created.body());
        UUID shopId = UUID.fromString(shop.get("id").asString());
        assertThat(created.headers().firstValue("Location")).contains("/shops/" + shopId);
        assertThat(shop.get("slug").asString()).isEqualTo(slug);
        assertThat(shop.get("status").asString()).isEqualTo("DRAFT");
        assertThat(shop.get("theme").get("primaryColor").asString()).isEqualTo("#0f766e");
        assertThat(shop.get("country").asString()).isEqualTo("CI");
        assertThat(shop.get("currency").asString()).isEqualTo("XOF");
        assertThat(shop.get("locale").asString()).isEqualTo("fr");
        verify(owners).claim(shopId);

        // Après /auth/refresh, le jeton porte la boutique : elle se relit.
        HttpResponse<String> read = send(get("/shops/" + shopId), tokens.owner(account, shopId));
        assertThat(read.statusCode()).isEqualTo(200);
        assertThat(json.readTree(read.body()).get("name").asString()).isEqualTo("Chez Awa");
    }

    @Test
    void tellsWhetherAnAddressIsFree() throws Exception {
        String slug = newSlug();

        assertThat(availability(slug)).isEqualTo("true/null");
        create(slug, "Chez Awa");
        assertThat(availability(slug)).isEqualTo("false/TAKEN");
        assertThat(availability("admin")).isEqualTo("false/RESERVED");
        assertThat(availability("Chez Awa")).isEqualTo("false/INVALID");
    }

    @Test
    void anAddressCanOnlyBeTakenOnce() throws Exception {
        String slug = newSlug();
        create(slug, "Première");

        HttpResponse<String> second = create(slug, "Seconde");

        assertThat(second.statusCode()).isEqualTo(409);
        assertThat(second.body()).contains("\"code\":\"slug.taken\"");
    }

    @Test
    void nothingIsKeptWhenIdentityRefuses() throws Exception {
        doThrow(new ShopRejectedException(ShopRejectedException.Reason.LIMIT_REACHED))
                .when(owners)
                .claim(any());
        String slug = newSlug();

        HttpResponse<String> response = create(slug, "Une de trop");

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("\"code\":\"shop.limit-reached\"");
        assertThat(availability(slug)).isEqualTo("true/null");
    }

    @Test
    void refusesInvalidRequests() throws Exception {
        assertThat(create(newSlug(), " A ").body()).contains("\"code\":\"shop.name-invalid\"");
        assertThat(create("www", "Chez Awa").body()).contains("\"code\":\"slug.reserved\"");
        assertThat(create("-awa", "Chez Awa").body()).contains("\"code\":\"slug.invalid\"");

        HttpResponse<String> noCategory =
                send(post("{\"name\":\"Chez Awa\",\"slug\":\"" + newSlug() + "\"}"), tokens.customer(account));
        assertThat(noCategory.statusCode()).isEqualTo(400);
        assertThat(noCategory.body()).contains("\"code\":\"shop.incomplete\"");
    }

    @Test
    void refusesAnUnknownOrClosedCountry() throws Exception {
        for (String country : new String[] {"\"XX\"", "\"SN\"", "\"ci\""}) {
            HttpResponse<String> response = createIn(country);
            assertThat(response.statusCode()).isEqualTo(400);
            assertThat(response.body()).contains("\"code\":\"shop.country-unavailable\"");
        }
    }

    @Test
    void aMissingCountryIsRefused() throws Exception {
        HttpResponse<String> response = send(
                post("{\"name\":\"Chez Awa\",\"slug\":\"" + newSlug()
                        + "\",\"category\":\"FOOD\",\"template\":\"GROCERY\"}"),
                tokens.customer(account));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("\"code\":\"shop.incomplete\"");
    }

    @Test
    void requiresSigningIn() throws Exception {
        HttpResponse<String> response = send(get("/shops/slug-available?slug=chez-awa"), null);

        assertThat(response.statusCode()).isEqualTo(401);
        // Un POST sans jeton est arrêté encore plus tôt, par la protection CSRF.
        assertThat(send(post("{}"), null).statusCode()).isEqualTo(403);
    }

    private HttpResponse<String> create(String slug, String name) throws Exception {
        String body = """
                {"name":"%s","slug":"%s","category":"FASHION_BEAUTY","template":"FASHION","country":"CI","primaryColor":"#0F766E"}
                """.formatted(name, slug);
        return send(post(body), tokens.customer(account));
    }

    private HttpResponse<String> createIn(String country) throws Exception {
        String body = """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":%s}
                """.formatted(newSlug(), country);
        return send(post(body), tokens.customer(account));
    }

    private String availability(String slug) throws Exception {
        HttpResponse<String> response = send(
                get("/shops/slug-available?slug=" + URLEncoder.encode(slug, StandardCharsets.UTF_8)),
                tokens.customer(account));
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode node = json.readTree(response.body());
        JsonNode reason = node.get("reason");
        return node.get("available").asBoolean() + "/"
                + (reason == null || reason.isNull() ? "null" : reason.asString());
    }

    private HttpRequest.Builder post(String body) {
        return HttpRequest.newBuilder(uri("/shops"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
    }

    private HttpRequest.Builder get(String path) {
        return HttpRequest.newBuilder(uri(path)).GET();
    }

    private HttpResponse<String> send(HttpRequest.Builder request, String token) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static String newSlug() {
        return "boutique-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
