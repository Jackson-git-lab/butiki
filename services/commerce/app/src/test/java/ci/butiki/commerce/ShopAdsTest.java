package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.media.MediaStorage;
import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopLifecycle;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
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

/** Publicités par HTTP avec PostgreSQL réel : ajout, ordre, lecture publique, isolation et effacement. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class ShopAdsTest {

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

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    List<ShopLifecycle> lifecycles;

    @MockitoBean
    ShopOwners owners;

    @MockitoBean
    MediaStorage mediaStorage;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void adsArePublishedInOrderFromTheShopImagesOnlyAndErasedWithTheShop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "pub-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account));
        UUID shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        String owner = tokens.owner(account, shopId);
        String base = "/shops/" + shopId + "/ads";
        UUID media = readyMedia(shopId);

        var foreign = send("POST", base, ad(readyMedia(UUID.randomUUID()), "Autre"), owner);
        assertThat(foreign.statusCode()).isEqualTo(400);
        assertThat(foreign.body()).contains("mediaId");

        var first = send("POST", base, ad(media, "Un"), owner);
        assertThat(first.statusCode()).as(first.body()).isEqualTo(201);
        String one = json.readTree(first.body()).get("id").asString();
        String two = json.readTree(send("POST", base, ad(media, "Deux"), owner).body())
                .get("id")
                .asString();
        assertThat(send(
                                "PUT",
                                base + "/order",
                                "{\"kind\":\"SLIDE\",\"ids\":[\"%s\",\"%s\"]}".formatted(two, one),
                                owner)
                        .statusCode())
                .isEqualTo(200);
        assertThat(send("PUT", base + "/settings", "{\"ticker\":[\"Ouvert le dimanche\"]}", owner)
                        .statusCode())
                .isEqualTo(200);

        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner);
        TestSubscriptions.activate(jdbc, shopId);
        send("POST", "/shops/" + shopId + "/publish", null, owner);
        JsonNode shown = json.readTree(
                send("GET", "/public/shops/" + slug + "/ads", null, null).body());
        assertThat(shown.get("slides").get(0).get("title").asString()).isEqualTo("Deux");
        assertThat(shown.get("slides").get(0).get("srcset").asString()).contains(shopId.toString());
        assertThat(shown.get("ticker").get(0).asString()).isEqualTo("Ouvert le dimanche");

        ShopContext.run(shopId, () -> lifecycles.forEach(module -> module.purge(shopId)));
        assertThat(count(shopId, "shop.shop_ads")).isZero();
        assertThat(count(shopId, "shop.shop_ad_settings")).isZero();
    }

    private static String ad(UUID mediaId, String title) {
        return "{\"kind\":\"SLIDE\",\"mediaId\":\"%s\",\"title\":\"%s\",\"tone\":\"DARK\",\"targetType\":\"COLLECTION\"}"
                .formatted(mediaId, title);
    }

    private UUID readyMedia(UUID shopId) {
        UUID id = UUID.randomUUID();
        inShop(shopId, () -> jdbc.update("""
                insert into media.media (shop_id, id, status, content_type, size_bytes, width, height, widths)
                values (?, ?, 'READY', 'image/png', 10, 800, 400, '{320,640}')
                """, shopId, id));
        return id;
    }

    private int count(UUID shopId, String table) {
        return ShopContext.run(
                shopId,
                () -> transactions.execute(tx -> jdbc.queryForObject("select count(*) from " + table, Integer.class)));
    }

    private void inShop(UUID shopId, Runnable work) {
        ShopContext.run(shopId, () -> transactions.executeWithoutResult(tx -> work.run()));
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
