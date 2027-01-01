package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Paiement à la livraison de bout en bout, avec PostgreSQL réel : commande d'un invité, stock réservé, puis
 * préparation, expédition et remise (ou annulation) par le commerçant, avec le stock et les événements de chaque
 * étape.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class MerchantOrderFlowTest {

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
        String slug = "flux-" + UUID.randomUUID().toString().substring(0, 8);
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

    private UUID product(Shop shop, int stock) throws Exception {
        var created = send(
                "POST",
                "/shops/" + shop.id() + "/products",
                "{\"name\":\"Pagne wax\",\"priceAmount\":5000,\"status\":\"ACTIVE\",\"stockQuantity\":" + stock + "}",
                shop.owner());
        return UUID.fromString(json.readTree(created.body()).get("id").asString());
    }

    /** Commande d'un invité, 2 pagnes à la livraison ; renvoie son identifiant. */
    private UUID placeOrder(Shop shop, UUID product) throws Exception {
        String body = """
                {"shopSlug":"%s","cartId":"%s",
                 "lines":[{"productId":"%s","variantId":null,"quantity":2,"seenPriceAmount":5000}],
                 "customer":{"name":"Awa K.","phone":"0712345678"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":null},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":11500,"smsMarketingConsent":false}
                """.formatted(shop.slug(), UUID.randomUUID(), product);
        var response = send("POST", "/orders", body, null, UUID.randomUUID());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(json.readTree(response.body()).get("id").asString());
    }

    private HttpResponse<String> changeStatus(Shop shop, UUID orderId, String status) throws Exception {
        return send(
                "POST",
                "/shops/" + shop.id() + "/orders/" + orderId + "/status",
                "{\"status\":\"" + status + "\"}",
                shop.owner());
    }

    private int stockOf(Shop shop, UUID productId) {
        return ShopContext.run(
                shop.id(),
                () -> new TransactionTemplate(transactionManager)
                        .execute(status -> jdbc.queryForObject(
                                "select stock_quantity from catalog.products where id = ?", Integer.class, productId)));
    }

    private String reservationOf(UUID orderId) {
        return jdbc.queryForObject(
                "select status from catalog.stock_reservations where order_id = ?", String.class, orderId);
    }

    private List<String> eventsOf(UUID orderId) {
        return jdbc.queryForList("""
                select type from orders.outbox_events
                where payload->>'orderId' = ? order by occurred_at, id
                """, String.class, orderId.toString());
    }

    @Test
    void anOrderGoesFromTheCustomersCartToDeliveryAndTheStockIsConsumed() throws Exception {
        Shop shop = publishedShop();
        UUID product = product(shop, 10);

        UUID orderId = placeOrder(shop, product);

        assertThat(stockOf(shop, product)).as("réservé à la commande").isEqualTo(8);
        assertThat(reservationOf(orderId)).isEqualTo("ACTIVE");
        var pending = send("GET", "/shops/" + shop.id() + "/orders?status=PENDING_PAYMENT", null, shop.owner());
        assertThat(pending.statusCode()).isEqualTo(200);
        JsonNode page = json.readTree(pending.body());
        assertThat(page.get("totalItems").asInt()).isEqualTo(1);
        assertThat(page.get("items").get(0).get("id").asString()).isEqualTo(orderId.toString());
        assertThat(page.get("items").get(0).get("itemCount").asInt()).isEqualTo(2);

        for (String status : List.of("PREPARING", "SHIPPED", "DELIVERED")) {
            var response = changeStatus(shop, orderId, status);
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            assertThat(json.readTree(response.body()).get("status").asString()).isEqualTo(status);
        }

        assertThat(stockOf(shop, product)).as("sorti pour de bon").isEqualTo(8);
        assertThat(reservationOf(orderId)).isEqualTo("CONSUMED");
        assertThat(eventsOf(orderId))
                .containsExactly(
                        "commerce.order.created",
                        "commerce.order.preparing",
                        "commerce.order.shipped",
                        "commerce.order.delivered");

        var detail = send("GET", "/shops/" + shop.id() + "/orders/" + orderId, null, shop.owner());
        JsonNode order = json.readTree(detail.body());
        assertThat(order.get("history")).hasSize(4);
        assertThat(order.get("nextStatuses")).isEmpty();
        assertThat(order.get("customer").get("phone").asString()).startsWith("+225");

        var delivered = send("GET", "/shops/" + shop.id() + "/orders?status=DELIVERED", null, shop.owner());
        assertThat(json.readTree(delivered.body()).get("totalItems").asInt()).isEqualTo(1);
    }

    @Test
    void repeatingATransitionAnswersTheSameOrderWithoutANewEvent() throws Exception {
        Shop shop = publishedShop();
        UUID orderId = placeOrder(shop, product(shop, 5));

        assertThat(changeStatus(shop, orderId, "PREPARING").statusCode()).isEqualTo(200);
        var again = changeStatus(shop, orderId, "PREPARING");

        assertThat(again.statusCode()).isEqualTo(200);
        assertThat(json.readTree(again.body()).get("history")).hasSize(2);
        assertThat(eventsOf(orderId)).containsExactly("commerce.order.created", "commerce.order.preparing");
    }

    @Test
    void aForbiddenTransitionIsRefusedWithAStableCode() throws Exception {
        Shop shop = publishedShop();
        UUID product = product(shop, 5);
        UUID orderId = placeOrder(shop, product);

        var skipped = changeStatus(shop, orderId, "DELIVERED");
        assertThat(skipped.statusCode()).isEqualTo(409);
        JsonNode problem = json.readTree(skipped.body());
        assertThat(problem.get("code").asString()).isEqualTo("order.transition-forbidden");
        assertThat(problem.get("from").asString()).isEqualTo("PENDING_PAYMENT");
        assertThat(problem.get("to").asString()).isEqualTo("DELIVERED");
        assertThat(changeStatus(shop, orderId, "PAID").statusCode()).isEqualTo(409);

        assertThat(changeStatus(shop, orderId, "CANCELLED").statusCode()).isEqualTo(200);
        assertThat(changeStatus(shop, orderId, "PREPARING").statusCode()).isEqualTo(409);
        assertThat(changeStatus(shop, orderId, "NOPE").statusCode()).isEqualTo(400);
        assertThat(stockOf(shop, product)).isEqualTo(5);
    }

    @Test
    void cancellingAfterPreparationGivesTheStockBack() throws Exception {
        Shop shop = publishedShop();
        UUID product = product(shop, 10);
        UUID orderId = placeOrder(shop, product);
        assertThat(stockOf(shop, product)).isEqualTo(8);
        changeStatus(shop, orderId, "PREPARING");
        changeStatus(shop, orderId, "SHIPPED");

        var cancelled = changeStatus(shop, orderId, "CANCELLED");

        assertThat(cancelled.statusCode()).isEqualTo(200);
        assertThat(stockOf(shop, product)).isEqualTo(10);
        assertThat(reservationOf(orderId)).isEqualTo("RELEASED");
        assertThat(eventsOf(orderId)).last().isEqualTo("commerce.order.cancelled");
        assertThat(jdbc.queryForObject("""
                        select payload->>'reason' from orders.outbox_events
                        where type = 'commerce.order.cancelled' and payload->>'orderId' = ?
                        """, String.class, orderId.toString())).isEqualTo("MERCHANT");
        assertThat(changeStatus(shop, orderId, "CANCELLED").statusCode())
                .as("rejoué")
                .isEqualTo(200);
        assertThat(stockOf(shop, product)).as("rendu une seule fois").isEqualTo(10);
    }

    @Test
    void anotherShopsMerchantCannotSeeNorChangeTheOrders() throws Exception {
        Shop shop = publishedShop();
        Shop other = publishedShop();
        UUID product = product(shop, 5);
        UUID orderId = placeOrder(shop, product);

        // Sur la boutique d'un autre : refusé avant même d'arriver au contrôleur.
        String intruder = other.owner();
        assertThat(send("GET", "/shops/" + shop.id() + "/orders", null, intruder)
                        .statusCode())
                .isEqualTo(403);
        assertThat(send("GET", "/shops/" + shop.id() + "/orders/" + orderId, null, intruder)
                        .statusCode())
                .isEqualTo(403);
        assertThat(send(
                                "POST",
                                "/shops/" + shop.id() + "/orders/" + orderId + "/status",
                                "{\"status\":\"PREPARING\"}",
                                intruder)
                        .statusCode())
                .isEqualTo(403);
        assertThat(send("GET", "/shops/" + shop.id() + "/orders", null, null).statusCode())
                .isEqualTo(401);
        // Sur sa propre boutique avec la commande d'une autre : introuvable, jamais modifiée.
        assertThat(send("GET", "/shops/" + other.id() + "/orders/" + orderId, null, intruder)
                        .statusCode())
                .isEqualTo(404);
        assertThat(changeStatus(other, orderId, "PREPARING").statusCode()).isEqualTo(404);
        assertThat(send(
                                "POST",
                                "/shops/" + other.id() + "/orders/" + orderId + "/refund",
                                "{\"mode\":\"TRANSFER_FROM_STORE\"}",
                                intruder)
                        .statusCode())
                .isEqualTo(404);
        assertThat(json.readTree(send("GET", "/shops/" + other.id() + "/orders", null, intruder)
                                .body())
                        .get("totalItems")
                        .asInt())
                .isZero();

        assertThat(json.readTree(send("GET", "/shops/" + shop.id() + "/orders/" + orderId, null, shop.owner())
                                .body())
                        .get("status")
                        .asString())
                .isEqualTo("PENDING_PAYMENT");
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        return send(method, path, body, token, null);
    }

    private HttpResponse<String> send(String method, String path, String body, String token, UUID idempotencyKey)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey.toString());
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
