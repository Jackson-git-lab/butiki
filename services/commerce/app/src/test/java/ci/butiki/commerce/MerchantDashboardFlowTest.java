package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * L'accueil du back-office sur PostgreSQL réel : les requêtes agrégées, les bornes de la semaine et l'isolation
 * entre boutiques.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class MerchantDashboardFlowTest {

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
    PlatformTransactionManager transactionManager;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private record Shop(String slug, UUID id, String owner) {}

    private Shop publishedShop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "accueil-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account));
        UUID shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        String owner = tokens.owner(account, shopId);
        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner);
        send("PUT", "/shops/" + shopId + "/delivery/options", """
                {"pickup":true,"cashOnDelivery":true,"freeShippingFromAmount":null}
                """, owner);
        send("POST", "/shops/" + shopId + "/delivery/zones", """
                {"name":"Abidjan nord","areas":["Cocody"],"feeAmount":1500,"delay":"2 h"}
                """, owner);
        TestSubscriptions.activate(jdbc, shopId);
        send("POST", "/shops/" + shopId + "/publish", null, owner);
        return new Shop(slug, shopId, owner);
    }

    private UUID product(Shop shop, String name, int stock, int alertAt) throws Exception {
        var created =
                send("POST", "/shops/" + shop.id() + "/products", """
                {"name":"%s","priceAmount":5000,"status":"ACTIVE","stockQuantity":%d,"lowStockThreshold":%d}
                """.formatted(name, stock, alertAt), shop.owner());
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        return UUID.fromString(json.readTree(created.body()).get("id").asString());
    }

    /** Commande d'un invité, 2 articles à la livraison (11 500 avec la livraison). */
    private UUID placeOrder(Shop shop, UUID product) throws Exception {
        String body = """
                {"shopSlug":"%s","cartId":"%s",
                 "lines":[{"productId":"%s","variantId":null,"quantity":2,"seenPriceAmount":5000}],
                 "customer":{"name":"Awa K.","phone":"0712345678"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":null},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":11500,"smsMarketingConsent":false}
                """.formatted(shop.slug(), UUID.randomUUID(), product);
        var response = send("POST", "/orders", body, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(json.readTree(response.body()).get("id").asString());
    }

    private void backdate(Shop shop, UUID orderId, int days) {
        ShopContext.run(
                shop.id(),
                () -> new TransactionTemplate(transactionManager)
                        .execute(status -> jdbc.update(
                                "update orders.orders set created_at = created_at - make_interval(days => ?)"
                                        + " where id = ?",
                                days,
                                orderId)));
    }

    private JsonNode dashboard(Shop shop) throws Exception {
        var response = send("GET", "/shops/" + shop.id() + "/dashboard", null, shop.owner());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json.readTree(response.body());
    }

    @Test
    void salesOrdersToHandleAndLowStockComeFromTheShopOnly() throws Exception {
        Shop shop = publishedShop();
        UUID wax = product(shop, "Pagne wax", 20, 0);
        product(shop, "Sandales", 4, 0);
        product(shop, "Sac", 8, 10);
        product(shop, "Foulard", 8, 2);
        placeOrder(shop, wax);
        UUID old = placeOrder(shop, wax);
        backdate(shop, old, 8);
        UUID cancelled = placeOrder(shop, wax);
        send(
                "POST",
                "/shops/" + shop.id() + "/orders/" + cancelled + "/status",
                "{\"status\":\"CANCELLED\"}",
                shop.owner());

        JsonNode dashboard = dashboard(shop);

        assertThat(dashboard.get("currency").asString()).isEqualTo("XOF");
        assertThat(dashboard.get("timeZone").asString()).isEqualTo("Africa/Abidjan");
        for (String period : new String[] {"today", "week"}) {
            assertThat(dashboard.get(period).get("orderCount").asInt())
                    .as(period)
                    .isEqualTo(1);
            assertThat(dashboard.get(period).get("revenue").asLong()).as(period).isEqualTo(11_500);
        }
        // L'ancienne commande reste à traiter : seules les ventes sont bornées dans le temps.
        assertThat(dashboard.get("toHandle").get("total").asInt()).isEqualTo(2);
        assertThat(dashboard.get("toHandle").get("awaitingCashOnDelivery").asInt())
                .isEqualTo(2);
        JsonNode lowStock = dashboard.get("lowStock");
        assertThat(lowStock.get("total").asInt()).isEqualTo(2);
        assertThat(lowStock.get("items").get(0).get("name").asString()).isEqualTo("Sandales");
        assertThat(lowStock.get("items").get(0).get("threshold").asInt()).isEqualTo(5);
        assertThat(lowStock.get("items").get(1).get("name").asString()).isEqualTo("Sac");

        Shop other = publishedShop();
        JsonNode empty = dashboard(other);
        assertThat(empty.get("week").get("orderCount").asInt()).isZero();
        assertThat(empty.get("week").get("revenue").asLong()).isZero();
        assertThat(empty.get("toHandle").get("total").asInt()).isZero();
        assertThat(empty.get("lowStock").get("total").asInt()).isZero();

        String path = "/shops/" + shop.id() + "/dashboard";
        assertThat(send("GET", path, null, other.owner()).statusCode()).isEqualTo(403);
        assertThat(send("GET", path, null, null).statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if ("/orders".equals(path)) {
            request.header("Idempotency-Key", UUID.randomUUID().toString());
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
