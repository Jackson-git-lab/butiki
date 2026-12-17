package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ci.butiki.commerce.catalog.StockReservationExpiry;
import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * De la commande à payer en ligne au résultat du paiement reçu de RabbitMQ, avec PostgreSQL réel : paiement à temps,
 * tardif, refusé, et en même temps que l'expiration.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class, StockReservationTest.TestClock.class})
// Les expirations sont lancées à la main, à l'heure du test.
@TestPropertySource(properties = "butiki.stock.expiry.interval=1h")
class PaymentSagaTest {

    private static final String LEGAL = """
            {"sellerName":"Awa Koné","address":"Cocody Riviera 2, Abidjan","email":"awa@example.com",
             "phone":"+2250712345678","taxesIncluded":true}
            """;

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    StockReservationExpiry expiry;

    @Autowired
    StockReservationTest.MutableClock clock;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    RabbitTemplate rabbit;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @AfterEach
    void backToNow() {
        clock.reset();
    }

    private record Shop(String slug, UUID id, String owner) {}

    @Test
    void aConfirmedPaymentPaysTheOrderOnce() throws Exception {
        Shop shop = shop();
        UUID product = product(shop, 10);
        UUID order = order(shop, product);
        UUID payment = UUID.randomUUID();
        String event = confirmed(shop, order, payment, false);

        send(event);
        awaitStatus(shop, order, "PAID");
        // Le même événement, puis un échec et un autre paiement : ce dernier, refusé, sert de repère de traitement.
        send(event);
        send(envelope(shop, "payments.payment.failed", """
                {"paymentId":"%s","orderId":"%s","provider":"WAVE","reason":"DECLINED"}
                """.formatted(UUID.randomUUID(), order)));
        send(confirmed(shop, order, UUID.randomUUID(), false));
        awaitEvents(shop, order, "commerce.order.payment-declined", 1);

        assertThat(events(shop, order, "commerce.order.paid")).hasSize(1);
        assertFollowsSchema(events(shop, order, "commerce.order.paid").getFirst(), "commerce.order.paid.v1.json");
        assertDeclined(shop, order, "ALREADY_PAID");
        assertThat(column(shop, order, "payment_id")).isEqualTo(payment.toString());
        assertThat(column(shop, order, "paid_late")).isEqualTo("false");
        assertThat(reservation(order)).isEqualTo("CONSUMED");

        // Payée, la commande ne perd plus son stock à l'échéance.
        clock.advance(Duration.ofMinutes(16));
        expiry.expireDue();
        assertThat(column(shop, order, "status")).isEqualTo("PAID");
        assertThat(stock(shop, product)).isEqualTo(9);
    }

    @Test
    void aLatePaymentTakesTheOrderBackWhenTheStockIsThere() throws Exception {
        Shop shop = shop();
        UUID product = product(shop, 1);
        UUID order = order(shop, product);
        expire();
        assertThat(column(shop, order, "status")).isEqualTo("CANCELLED");
        assertThat(stock(shop, product)).isEqualTo(1);

        send(confirmed(shop, order, UUID.randomUUID(), true));
        awaitStatus(shop, order, "PAID");

        assertThat(column(shop, order, "paid_late")).isEqualTo("true");
        assertThat(stock(shop, product)).isZero();
        assertThat(reservation(order)).isEqualTo("CONSUMED");
        assertThat(events(shop, order, "commerce.order.paid")).hasSize(1);
    }

    @Test
    void aLatePaymentWithoutStockIsDeclinedAndTakesNothing() throws Exception {
        Shop shop = shop();
        UUID kept = product(shop, 3);
        UUID gone = product(shop, 1);
        UUID order = order(shop, kept, gone);
        expire();
        order(shop, gone);
        UUID payment = UUID.randomUUID();
        String event = confirmed(shop, order, payment, true, 11_500);

        send(event);
        awaitEvents(shop, order, "commerce.order.payment-declined", 1);
        send(event);

        assertThat(column(shop, order, "status")).isEqualTo("CANCELLED");
        assertDeclined(shop, order, "STOCK_INSUFFICIENT");
        assertThat(stock(shop, kept)).isEqualTo(3);
        assertThat(stock(shop, gone)).isZero();
        assertThat(reservation(order)).isEqualTo("EXPIRED");
        assertThat(events(shop, order, "commerce.order.paid")).isEmpty();
    }

    @Test
    void aPaymentForAnOrderCancelledByTheMerchantIsDeclined() throws Exception {
        Shop shop = shop();
        UUID product = product(shop, 2);
        UUID order = order(shop, product);
        send("POST", "/shops/" + shop.id() + "/orders/" + order + "/status", """
                {"status":"CANCELLED"}
                """, shop.owner());

        send(confirmed(shop, order, UUID.randomUUID(), false));
        awaitEvents(shop, order, "commerce.order.payment-declined", 1);

        assertThat(column(shop, order, "status")).isEqualTo("CANCELLED");
        assertDeclined(shop, order, "ORDER_CANCELLED");
        assertThat(stock(shop, product)).isEqualTo(2);
    }

    @Test
    void confirmationsAndExpiryAtTheSameTimeLeaveEveryOrderPaid() throws Exception {
        Shop shop = shop();
        UUID product = product(shop, 6);
        List<UUID> orders = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            orders.add(order(shop, product));
        }
        clock.advance(Duration.ofMinutes(16));

        for (UUID order : orders) {
            send(confirmed(shop, order, UUID.randomUUID(), true));
        }
        expiry.expireDue();

        for (UUID order : orders) {
            awaitStatus(shop, order, "PAID");
            assertThat(reservation(order)).isEqualTo("CONSUMED");
            assertThat(events(shop, order, "commerce.order.paid")).hasSize(1);
            assertThat(events(shop, order, "commerce.order.payment-declined")).isEmpty();
        }
        assertThat(stock(shop, product)).isZero();
    }

    @Test
    void onlyTheOwnerRefundsAnOrder() throws Exception {
        Shop shop = shop();
        UUID order = order(shop, product(shop, 2));
        send(confirmed(shop, order, UUID.randomUUID(), false));
        awaitStatus(shop, order, "PAID");
        String path = "/shops/" + shop.id() + "/orders/" + order + "/refund";
        String body = """
                {"mode":"TRANSFER_FROM_STORE"}
                """;

        var employee = send("POST", path, body, tokens.staff(UUID.randomUUID(), shop.id()));
        assertThat(employee.statusCode()).isEqualTo(403);
        assertThat(column(shop, order, "status")).isEqualTo("PAID");
        assertThat(events(shop, order, "commerce.order.refunded")).isEmpty();

        var owner = send("POST", path, body, shop.owner());
        assertThat(owner.statusCode()).as(owner.body()).isEqualTo(200);
        assertThat(column(shop, order, "status")).isEqualTo("REFUNDED");
    }

    private void expire() {
        clock.advance(Duration.ofMinutes(16));
        expiry.expireDue();
        clock.reset();
    }

    private Shop shop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "saga-" + UUID.randomUUID().toString().substring(0, 8);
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
        inShop(
                shopId,
                () -> jdbc.update(
                        "insert into orders.online_payment_status (shop_id, status, changed_at)"
                                + " values (?, 'READY', now())",
                        shopId));
        return new Shop(slug, shopId, owner);
    }

    /** Produit à 5 000 FCFA. */
    private UUID product(Shop shop, int stock) throws Exception {
        var created = send(
                "POST",
                "/shops/" + shop.id() + "/products",
                "{\"name\":\"Pagne wax\",\"priceAmount\":5000,\"status\":\"ACTIVE\",\"stockQuantity\":" + stock + "}",
                shop.owner());
        return UUID.fromString(json.readTree(created.body()).get("id").asString());
    }

    /** Commande Wave d'un article de chaque produit, livrée à Cocody. */
    private UUID order(Shop shop, UUID... products) throws Exception {
        String lines = String.join(
                ",",
                Arrays.stream(products)
                        .map(p -> "{\"productId\":\"%s\",\"variantId\":null,\"quantity\":1,\"seenPriceAmount\":5000}"
                                .formatted(p))
                        .toList());
        // Total et frais de la livraison : 6 500 puis 11 500 à recevoir, frais de paiement en plus.
        long payable = products.length == 1 ? 6_768 : 11_973;
        String body = """
                {"shopSlug":"%s","cartId":"%s","lines":[%s],
                 "customer":{"name":"Awa K.","phone":"0712%06d"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":null},
                 "paymentMethod":"WAVE","expectedPayableAmount":%d,"smsMarketingConsent":false}
                """.formatted(shop.slug(), UUID.randomUUID(), lines, (int) (Math.random() * 1_000_000), payable);
        var created = send("POST", "/orders", body, null);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        return UUID.fromString(json.readTree(created.body()).get("id").asString());
    }

    private String confirmed(Shop shop, UUID order, UUID payment, boolean late) {
        return confirmed(shop, order, payment, late, 6_500);
    }

    private String confirmed(Shop shop, UUID order, UUID payment, boolean late, long amount) {
        return envelope(shop, "payments.payment.confirmed", """
                {"paymentId":"%s","orderId":"%s","provider":"WAVE","amount":%d,"currency":"XOF",
                 "providerReference":"tx-1","purpose":"ORDER","late":%s}
                """.formatted(payment, order, amount, late));
    }

    private static String envelope(Shop shop, String type, String data) {
        return """
                {"id":"%s","type":"%s","version":1,"occurredAt":"%s","shopId":"%s","correlationId":"test","data":%s}
                """.formatted(UUID.randomUUID(), type, Instant.now(), shop.id(), data);
    }

    private void send(String event) {
        String type = json.readTree(event).get("type").asString();
        rabbit.send(
                "butiki.payments", type, new Message(event.getBytes(StandardCharsets.UTF_8), new MessageProperties()));
    }

    private <T> T inShop(UUID shopId, Supplier<T> work) {
        return ShopContext.run(shopId, () -> transactions.execute(tx -> work.get()));
    }

    private String column(Shop shop, UUID order, String name) {
        return inShop(
                shop.id(),
                () -> jdbc.queryForObject(
                        "select " + name + "::text from orders.orders where id = ?", String.class, order));
    }

    private int stock(Shop shop, UUID product) {
        return inShop(
                shop.id(),
                () -> jdbc.queryForObject(
                        "select stock_quantity from catalog.products where id = ?", Integer.class, product));
    }

    private String reservation(UUID order) {
        return jdbc.queryForObject(
                "select status from catalog.stock_reservations where order_id = ?", String.class, order);
    }

    private List<JsonNode> events(Shop shop, UUID order, String type) {
        return jdbc
                .queryForList(
                        "select payload::text from orders.outbox_events"
                                + " where shop_id = ? and type = ? and payload->>'orderId' = ?",
                        String.class,
                        shop.id(),
                        type,
                        order.toString())
                .stream()
                .map(json::readTree)
                .toList();
    }

    private void awaitStatus(Shop shop, UUID order, String status) {
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(column(shop, order, "status")).isEqualTo(status));
    }

    private void awaitEvents(Shop shop, UUID order, String type, int count) {
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(events(shop, order, type)).hasSize(count));
    }

    private void assertDeclined(Shop shop, UUID order, String reason) throws Exception {
        JsonNode declined =
                events(shop, order, "commerce.order.payment-declined").getFirst();
        assertThat(declined.get("reason").asString()).isEqualTo(reason);
        assertFollowsSchema(declined, "commerce.order.payment-declined.v1.json");
    }

    private void assertFollowsSchema(JsonNode data, String file) throws Exception {
        JsonNode schema = json.readTree(Files.readString(Path.of("..", "..", "..", "contracts", "events", file)));
        assertThat(data.propertyNames())
                .containsExactlyInAnyOrderElementsOf(schema.get("properties").propertyNames());
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
