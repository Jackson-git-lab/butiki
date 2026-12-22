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

/** Les statistiques du back-office sur PostgreSQL réel : agrégations, ventes payées seulement, isolation. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class MerchantStatsFlowTest {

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
        String slug = "stats-" + UUID.randomUUID().toString().substring(0, 8);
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

    private JsonNode stats(Shop shop, String query) throws Exception {
        var response = send("GET", "/shops/" + shop.id() + "/stats/overview" + query, null, shop.owner());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private void status(Shop shop, UUID order, String status) throws Exception {
        var response = send(
                "POST",
                "/shops/" + shop.id() + "/orders/" + order + "/status",
                "{\"status\":\"" + status + "\"}",
                shop.owner());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    @Test
    void onlyPaidOrdersCountAndShopsStayApart() throws Exception {
        Shop shop = publishedShop();
        UUID wax = product(shop, "Pagne wax", 50, 0);
        UUID delivered = placeOrder(shop, wax);
        status(shop, delivered, "PREPARING");
        status(shop, delivered, "SHIPPED");
        status(shop, delivered, "DELIVERED");
        placeOrder(shop, wax); // à payer à la livraison, pas encore payée : ne compte pas
        UUID cancelled = placeOrder(shop, wax);
        status(shop, cancelled, "CANCELLED");
        UUID previous = placeOrder(shop, wax);
        status(shop, previous, "PREPARING");
        status(shop, previous, "SHIPPED");
        status(shop, previous, "DELIVERED");
        backdate(shop, previous, 10);

        JsonNode week = stats(shop, "?days=7");

        assertThat(week.get("currency").asString()).isEqualTo("XOF");
        assertThat(week.get("totals").get("orderCount").asInt()).isEqualTo(1);
        assertThat(week.get("totals").get("revenue").asLong()).isEqualTo(11_500);
        assertThat(week.get("totals").get("averageBasket").asLong()).isEqualTo(11_500);
        assertThat(week.get("previousTotals").get("orderCount").asInt()).isEqualTo(1);
        assertThat(week.get("revenueChangeBps").asLong()).isZero();
        assertThat(week.get("series")).hasSize(7);
        assertThat(week.get("series").get(6).get("revenue").asLong()).isEqualTo(11_500);
        assertThat(week.get("topProducts").get(0).get("name").asString()).isEqualTo("Pagne wax");
        assertThat(week.get("topProducts").get(0).get("quantity").asInt()).isEqualTo(2);
        long delivered7 = 0;
        long cancelled7 = 0;
        for (JsonNode share : week.get("byStatus")) {
            if (share.get("status").asString().equals("DELIVERED")) {
                delivered7 = share.get("count").asLong();
            }
            if (share.get("status").asString().equals("CANCELLED")) {
                cancelled7 = share.get("count").asLong();
            }
        }
        assertThat(delivered7).isEqualTo(1);
        assertThat(cancelled7).isEqualTo(1);

        JsonNode month = stats(shop, "?days=30&granularity=WEEK");
        assertThat(month.get("totals").get("orderCount").asInt()).isEqualTo(2);
        assertThat(month.get("totals").get("revenue").asLong()).isEqualTo(23_000);

        Shop other = publishedShop();
        JsonNode empty = stats(other, "");
        assertThat(empty.get("totals").get("orderCount").asInt()).isZero();
        assertThat(empty.get("topProducts")).isEmpty();
        assertThat(empty.get("series")).hasSize(30);

        String path = "/shops/" + shop.id() + "/stats/overview";
        assertThat(send("GET", path, null, other.owner()).statusCode()).isEqualTo(403);
        assertThat(send("GET", path, null, null).statusCode()).isEqualTo(401);
        var tooLong = send("GET", path + "?from=2020-01-01&to=2026-12-01", null, shop.owner());
        assertThat(tooLong.statusCode()).isEqualTo(400);
        assertThat(json.readTree(tooLong.body()).get("code").asString()).isEqualTo("stats.invalid-period");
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
