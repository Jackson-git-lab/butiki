package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.media.MediaStorage;
import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

/**
 * Rejeu des effacements après la restauration d'une sauvegarde, sur des données telles qu'elles reviennent : ni effacées
 * ni fermées. Puis la liste copiée hors du serveur est relue avec la requête de production.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"butiki.privacy.replay-enabled=true", "butiki.shop.internal-token=secret-de-test"})
@Import({TestcontainersConfiguration.class, TestTokens.class})
class ErasureReplayTest {

    private static final String LEGAL = """
            {"sellerName":"Awa Koné","address":"Cocody Riviera 2, Abidjan","email":"awa@example.com",
             "phone":"+2250712345678","taxesIncluded":true}
            """;

    private static final String CLOSED_AT = "2025-01-15T10:30:00.123456Z";

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    PostgreSQLContainer postgres;

    @MockitoBean
    ShopOwners owners;

    // Pas de stockage objet dans ce test : la purge y trouve un dossier vide.
    @MockitoBean
    MediaStorage mediaStorage;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private record Shop(String slug, UUID id, String productId, String owner) {}

    @Test
    void customersAndClosedShopsAreErasedAgain() throws Exception {
        Shop shop = publishedShop();
        UUID finished = order(shop, "+2250700000001", null);
        UUID running = order(shop, "+2250700000002", null);
        cancel(shop, finished);
        UUID first = customerOf(shop, finished);
        UUID second = customerOf(shop, running);
        String customers = """
                {"customers":[{"shopId":"%1$s","customerId":"%2$s"},{"shopId":"%1$s","customerId":"%3$s"},
                              {"shopId":"%1$s","customerId":"%4$s"}]}""".formatted(shop.id(), first, second, UUID.randomUUID());

        assertThat(replay("customers", customers, "faux").statusCode()).isEqualTo(403);
        assertThat(replay("customers", customers, "secret-de-test").body())
                .isEqualTo("{\"done\":1,\"pending\":1,\"absent\":1}");
        assertThat(column(shop, "customer_name", finished)).isNull();
        assertThat(column(shop, "customer_name", running)).isEqualTo("Awa K.");

        cancel(shop, running);
        String shops = """
                {"shops":[{"shopId":"%s","closedAt":"%s","purged":true},
                          {"shopId":"%s","closedAt":"%s","purged":true}]}""".formatted(shop.id(), CLOSED_AT, UUID.randomUUID(), CLOSED_AT);
        for (int time = 0; time < 2; time++) {
            var response = replay("shops", shops, "secret-de-test");
            assertThat(response.body()).isEqualTo("{\"done\":1,\"pending\":0,\"absent\":1}");
        }

        assertThat(inShop(
                        shop,
                        () -> jdbc.queryForObject(
                                "select status = 'CLOSED' and legal is null and purged_at is not null"
                                        + " from shop.shops where id = ?",
                                Boolean.class,
                                shop.id())))
                .isTrue();
        assertThat(column(shop, "customer_name", running)).isNull();
        assertThat(((Number) column(shop, "total_amount", running)).longValue()).isEqualTo(11_500);
        assertThat(exportedList())
                .contains(
                        "client " + shop.id() + " " + first,
                        "client " + shop.id() + " " + second,
                        "purgee " + shop.id() + " " + CLOSED_AT);
    }

    /** La requête de production, en superutilisateur comme effacements/exporter.sh. */
    private List<String> exportedList() throws Exception {
        String sql = Files.readString(Path.of("../../../infra/prod/effacements/commerce.sql"));
        List<String> lines = new ArrayList<>();
        try (var connection = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                lines.add(rows.getString(1));
            }
        }
        return lines;
    }

    private HttpResponse<String> replay(String what, String body, String secret) throws Exception {
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/internal/privacy/replay/" + what))
                .header("X-Internal-Token", secret)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private void cancel(Shop shop, UUID order) throws Exception {
        var response = send(
                "POST",
                "/shops/" + shop.id() + "/orders/" + order + "/status",
                "{\"status\":\"CANCELLED\"}",
                shop.owner());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    private UUID customerOf(Shop shop, UUID order) {
        return (UUID) column(shop, "shop_customer_id", order);
    }

    private <T> T inShop(Shop shop, Supplier<T> work) {
        return ShopContext.run(shop.id(), () -> transactions.execute(tx -> work.get()));
    }

    private Object column(Shop shop, String column, UUID order) {
        Map<String, Object> row = ShopContext.run(
                shop.id(),
                () -> transactions.execute(
                        tx -> jdbc.queryForMap("select " + column + " from orders.orders where id = ?", order)));
        return row.get(column);
    }

    private Shop publishedShop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "rejeu-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account));
        UUID shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        String owner = tokens.owner(account, shopId);
        String productId = json.readTree(send(
                                "POST",
                                "/shops/" + shopId + "/products",
                                "{\"name\":\"Pagne wax\",\"priceAmount\":5000,\"status\":\"ACTIVE\",\"stockQuantity\":50}",
                                owner)
                        .body())
                .get("id")
                .asString();
        // Sans les informations légales, la boutique ne se publie pas.
        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner);
        send("PUT", "/shops/" + shopId + "/delivery/options", """
                {"pickup":true,"cashOnDelivery":true,"freeShippingFromAmount":null}
                """, owner);
        send("POST", "/shops/" + shopId + "/delivery/zones", """
                {"name":"Abidjan nord","areas":["Cocody"],"feeAmount":1500,"delay":"2 h"}
                """, owner);
        TestSubscriptions.activate(jdbc, shopId);
        var published = send("POST", "/shops/" + shopId + "/publish", null, owner);
        assertThat(published.statusCode()).as(published.body()).isEqualTo(200);
        return new Shop(slug, shopId, productId, owner);
    }

    private UUID order(Shop shop, String phone, UUID account) throws Exception {
        String body = """
                {"shopSlug":"%s","cartId":"%s",
                 "lines":[{"productId":"%s","variantId":null,"quantity":2,"seenPriceAmount":5000}],
                 "customer":{"name":"Awa K.","phone":"%s"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":null},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":11500,"smsMarketingConsent":false}
                """.formatted(shop.slug(), UUID.randomUUID(), shop.productId(), phone);
        var response = send("POST", "/orders", body, account == null ? null : tokens.customer(account));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(json.readTree(response.body()).get("id").asString());
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (path.equals("/orders")) {
            request.header("Idempotency-Key", UUID.randomUUID().toString());
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
