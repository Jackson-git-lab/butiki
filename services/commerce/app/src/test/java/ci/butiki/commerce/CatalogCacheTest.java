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
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Cache-aside dans Valkey : deuxième lecture servie par le cache, invalidée dès que le produit change. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class CatalogCacheTest {

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    RedisCacheManager caches;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private final UUID shopId = UUID.randomUUID();

    @Autowired
    ShopRepository shops;

    @BeforeEach
    void createShop() {
        TestShops.create(shops, shopId, Country.CI);
    }

    @Test
    void secondReadIsAHitAndAChangeInvalidatesIt() throws Exception {
        String token = tokens.owner(UUID.randomUUID(), shopId);
        var created = send("POST", "/products", "{\"name\":\"Robe en wax\",\"priceAmount\":15000}", token);
        assertThat(created.statusCode()).isEqualTo(201);
        String id = json.readTree(created.body()).get("id").asString();
        RedisCache cache = (RedisCache) caches.getCache("catalog.product");
        long hits = cache.getStatistics().getHits();

        JsonNode first =
                json.readTree(send("GET", "/products/" + id, null, token).body());
        JsonNode second =
                json.readTree(send("GET", "/products/" + id, null, token).body());

        assertThat(second).isEqualTo(first);
        assertThat(cache.getStatistics().getHits()).isEqualTo(hits + 1);

        var updated = send(
                "PUT", "/products/" + id, """
                {"name":"Robe en wax bleue","priceAmount":16000,"version":%d}
                """.formatted(first.get("version").asLong()), token);
        assertThat(updated.statusCode()).isEqualTo(200);

        JsonNode afterChange =
                json.readTree(send("GET", "/products/" + id, null, token).body());
        assertThat(afterChange.get("name").asString()).isEqualTo("Robe en wax bleue");
        assertThat(afterChange.get("priceAmount").asLong()).isEqualTo(16000);
    }

    @Test
    void aCachedProductStaysInvisibleToAnotherShop() throws Exception {
        String token = tokens.owner(UUID.randomUUID(), shopId);
        String id = json.readTree(send("POST", "/products", "{\"name\":\"Pagne\",\"priceAmount\":5000}", token)
                        .body())
                .get("id")
                .asString();
        send("GET", "/products/" + id, null, token);

        UUID otherShop = UUID.randomUUID();
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/shops/" + otherShop + "/products/" + id))
                .header("Authorization", "Bearer " + tokens.owner(UUID.randomUUID(), otherShop))
                .GET()
                .build();

        assertThat(http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode())
                .isEqualTo(404);
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/shops/" + shopId + path))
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
