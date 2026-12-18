package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.commerce.catalog.StockReservationExpiry;
import ci.butiki.commerce.catalog.StockReservations;
import ci.butiki.commerce.catalog.StockReservations.Line;
import ci.butiki.commerce.catalog.StockUnavailableException;
import ci.butiki.commerce.orders.Actor;
import ci.butiki.commerce.orders.CancellationReason;
import ci.butiki.commerce.orders.Customer;
import ci.butiki.commerce.orders.IllegalTransitionException;
import ci.butiki.commerce.orders.NewOrder;
import ci.butiki.commerce.orders.Order;
import ci.butiki.commerce.orders.OrderLine;
import ci.butiki.commerce.orders.OrderStatus;
import ci.butiki.commerce.orders.Orders;
import ci.butiki.commerce.orders.PaymentMethod;
import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Réservation du stock avec PostgreSQL réel : commandes simultanées sur le dernier article, tout ou rien,
 * variantes, interblocages, annulation, expiration et Row-Level Security des lignes.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class, StockReservationTest.TestClock.class})
// La tâche planifiée ne passe qu'au démarrage : les expirations sont lancées à la main, à l'heure du test.
@TestPropertySource(properties = "butiki.stock.expiry.interval=1h")
class StockReservationTest {

    private static final String LEGAL = """
            {"sellerName":"Awa Koné","address":"Cocody Riviera 2, Abidjan","email":"awa@example.com",
             "phone":"+2250712345678","taxesIncluded":true}
            """;

    /** Horloge que le test fait avancer (les réservations échoient à l'heure de cette horloge). */
    static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now = new AtomicReference<>(Instant.now());

        void advance(Duration duration) {
            now.updateAndGet(t -> t.plus(duration));
        }

        void reset() {
            now.set(Instant.now());
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClock {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    Orders orders;

    @Autowired
    StockReservations reservations;

    @Autowired
    StockReservationExpiry expiry;

    @Autowired
    MutableClock clock;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @AfterEach
    void backToNow() {
        clock.reset();
    }

    private record Shop(String slug, UUID id, String owner) {}

    private Shop publishedShop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "stock-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account), null);
        UUID shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        String owner = tokens.owner(account, shopId);
        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner, null);
        send("PUT", "/shops/" + shopId + "/delivery/options", """
                {"pickup":true,"cashOnDelivery":true,"freeShippingFromAmount":null}
                """, owner, null);
        send("POST", "/shops/" + shopId + "/delivery/zones", """
                {"name":"Abidjan nord","areas":["Cocody"],"feeAmount":1500,"delay":"2 h"}
                """, owner, null);
        TestSubscriptions.activate(jdbc, shopId);
        send("POST", "/shops/" + shopId + "/publish", null, owner, null);
        return new Shop(slug, shopId, owner);
    }

    /** Produit à 5 000 FCFA, sans variante. */
    private UUID product(Shop shop, int stock) throws Exception {
        var created = send(
                "POST",
                "/shops/" + shop.id() + "/products",
                "{\"name\":\"Pagne wax\",\"priceAmount\":5000,\"status\":\"ACTIVE\",\"stockQuantity\":" + stock + "}",
                shop.owner(),
                null);
        return UUID.fromString(json.readTree(created.body()).get("id").asString());
    }

    /** Produit à une variante ; renvoie {produit, variante}. */
    private UUID[] productWithVariant(Shop shop, int variantStock) throws Exception {
        var created =
                send("POST", "/shops/" + shop.id() + "/products", """
                {"name":"Robe","priceAmount":5000,"status":"ACTIVE",
                 "variants":[{"options":{"Taille":"M"},"stockQuantity":%d}]}
                """.formatted(variantStock), shop.owner(), null);
        JsonNode product = json.readTree(created.body());
        return new UUID[] {
            UUID.fromString(product.get("id").asString()),
            UUID.fromString(product.get("variants").get(0).get("id").asString())
        };
    }

    private static String line(UUID productId, UUID variantId, int quantity) {
        return "{\"productId\":\"%s\",\"variantId\":%s,\"quantity\":%d,\"seenPriceAmount\":5000}"
                .formatted(productId, variantId == null ? "null" : "\"" + variantId + "\"", quantity);
    }

    private HttpResponse<String> order(Shop shop, String phone, int units, String... lines) throws Exception {
        String body =
                """
                {"shopSlug":"%s","cartId":"%s","lines":[%s],
                 "customer":{"name":"Awa K.","phone":"%s"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":null},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":%d,"smsMarketingConsent":false}
                """.formatted(shop.slug(), UUID.randomUUID(), String.join(",", lines), phone, units * 5_000L + 1_500);
        return send("POST", "/orders", body, null, UUID.randomUUID());
    }

    /** Lance les envois en même temps et rend leurs réponses. */
    private List<HttpResponse<String>> together(List<Callable<HttpResponse<String>>> sends) throws Exception {
        var start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(sends.size());
        try {
            List<Future<HttpResponse<String>>> futures = new ArrayList<>();
            for (var send : sends) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return send.call();
                }));
            }
            start.countDown();
            List<HttpResponse<String>> responses = new ArrayList<>();
            for (var future : futures) {
                responses.add(future.get());
            }
            return responses;
        } finally {
            executor.shutdownNow();
        }
    }

    private static Map<Integer, Long> countByStatus(List<HttpResponse<String>> responses) {
        Map<Integer, Long> counts = new TreeMap<>();
        responses.forEach(r -> counts.merge(r.statusCode(), 1L, Long::sum));
        return counts;
    }

    private <T> T inShop(UUID shopId, Supplier<T> work) {
        return ShopContext.run(shopId, () -> new TransactionTemplate(transactionManager).execute(s -> work.get()));
    }

    private int stockOf(Shop shop, UUID productId) {
        return inShop(
                shop.id(),
                () -> jdbc.queryForObject(
                        "select stock_quantity from catalog.products where id = ?", Integer.class, productId));
    }

    private int variantStockOf(Shop shop, UUID variantId) {
        return inShop(
                shop.id(),
                () -> jdbc.queryForObject(
                        "select stock_quantity from catalog.product_variants where id = ?", Integer.class, variantId));
    }

    private long ordersOf(Shop shop) {
        return inShop(shop.id(), () -> jdbc.queryForObject("select count(*) from orders.orders", Long.class));
    }

    private long reservationsOf(Shop shop) {
        return jdbc.queryForObject(
                "select count(*) from catalog.stock_reservations where shop_id = ?", Long.class, shop.id());
    }

    private String statusOf(UUID orderId) {
        return jdbc.queryForObject(
                "select status from catalog.stock_reservations where order_id = ?", String.class, orderId);
    }

    @Test
    void twoOrdersForTheLastItemGiveOneOrderAndOneCartChanged() throws Exception {
        Shop shop = publishedShop();
        UUID product = product(shop, 1);

        var responses = together(List.of(
                () -> order(shop, "0712345601", 1, line(product, null, 1)),
                () -> order(shop, "0712345602", 1, line(product, null, 1))));

        assertThat(countByStatus(responses)).containsExactly(Map.entry(201, 1L), Map.entry(409, 1L));
        var refused = responses.stream()
                .filter(r -> r.statusCode() == 409)
                .findFirst()
                .orElseThrow();
        assertThat(refused.body()).contains("\"code\":\"order.cart-changed\"");
        assertThat(stockOf(shop, product)).isZero();
        assertThat(ordersOf(shop)).isEqualTo(1);
        assertThat(reservationsOf(shop)).isEqualTo(1);
    }

    @Test
    void tenOrdersForAVariantWithThreeInStockNeverOversell() throws Exception {
        Shop shop = publishedShop();
        UUID[] robe = productWithVariant(shop, 3);

        List<Callable<HttpResponse<String>>> sends = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String phone = "07123456" + (10 + i);
            sends.add(() -> order(shop, phone, 1, line(robe[0], robe[1], 1)));
        }
        var responses = together(sends);

        assertThat(countByStatus(responses)).containsExactly(Map.entry(201, 3L), Map.entry(409, 7L));
        assertThat(variantStockOf(shop, robe[1])).isZero();
        assertThat(stockOf(shop, robe[0]))
                .as("le produit suit la somme de ses variantes")
                .isZero();
        assertThat(ordersOf(shop)).isEqualTo(3);
        assertThat(reservationsOf(shop)).isEqualTo(3);
    }

    @Test
    void theSameKeySentTwiceAtOnceTakesTheStockOnce() throws Exception {
        Shop shop = publishedShop();
        UUID product = product(shop, 10);
        UUID key = UUID.randomUUID();
        String body = """
                {"shopSlug":"%s","cartId":"%s","lines":[%s],
                 "customer":{"name":"Awa K.","phone":"0712345603"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":null},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":11500,"smsMarketingConsent":false}
                """.formatted(shop.slug(), UUID.randomUUID(), line(product, null, 2));

        var responses = together(List.of(
                () -> send("POST", "/orders", body, null, key), () -> send("POST", "/orders", body, null, key)));

        assertThat(countByStatus(responses)).containsExactly(Map.entry(200, 1L), Map.entry(201, 1L));
        assertThat(stockOf(shop, product)).isEqualTo(8);
        assertThat(reservationsOf(shop)).isEqualTo(1);
    }

    @Test
    void aLineThatCannotBeServedLeavesTheOtherLinesAndTheOrderUntouched() throws Exception {
        Shop shop = publishedShop();
        UUID plenty = product(shop, 5);
        UUID scarce = product(shop, 1);

        var refusals = together(List.of(
                () -> order(shop, "0712345611", 2, line(plenty, null, 1), line(scarce, null, 1)),
                () -> order(shop, "0712345612", 2, line(plenty, null, 1), line(scarce, null, 1)),
                () -> order(shop, "0712345613", 2, line(plenty, null, 1), line(scarce, null, 1)),
                () -> order(shop, "0712345614", 2, line(plenty, null, 1), line(scarce, null, 1))));

        assertThat(countByStatus(refusals)).containsExactly(Map.entry(201, 1L), Map.entry(409, 3L));
        assertThat(stockOf(shop, plenty))
                .as("seule la commande acceptée a pris du stock")
                .isEqualTo(4);
        assertThat(stockOf(shop, scarce)).isZero();
        assertThat(ordersOf(shop)).isEqualTo(1);
        var next = order(shop, "0712345615", 1, line(plenty, null, 1));
        assertThat(json.readTree(next.body()).get("number").asString())
                .as("les commandes refusées n'ont consommé aucun numéro")
                .isEqualTo("1002");
    }

    @Test
    void aFailedReservationRollsBackTheOrderItWasWrittenWith() throws Exception {
        Shop shop = publishedShop();
        UUID plenty = product(shop, 5);
        UUID scarce = product(shop, 1);

        assertThatThrownBy(() -> inShop(shop.id(), () -> {
                    Order placed = orders.place(newOrder(PaymentMethod.CASH_ON_DELIVERY, plenty, 1));
                    reservations.reserve(
                            placed.getId(), List.of(new Line(plenty, null, 1), new Line(scarce, null, 3)), null);
                    return placed;
                }))
                .isInstanceOf(StockUnavailableException.class);

        assertThat(stockOf(shop, plenty)).isEqualTo(5);
        assertThat(stockOf(shop, scarce)).isEqualTo(1);
        assertThat(ordersOf(shop)).isZero();
        assertThat(reservationsOf(shop)).isZero();
    }

    @Test
    void aMerchantEditMadeOnAStaleVersionAfterAReservationIsRefused() throws Exception {
        Shop shop = publishedShop();
        UUID product = product(shop, 10);
        var read = json.readTree(send("GET", "/shops/" + shop.id() + "/products/" + product, null, shop.owner(), null)
                .body());
        long version = read.get("version").asLong();

        assertThat(order(shop, "0712345621", 1, line(product, null, 1)).statusCode())
                .isEqualTo(201);

        var edit = send(
                "PUT",
                "/shops/" + shop.id() + "/products/" + product,
                "{\"name\":\"Pagne wax\",\"priceAmount\":5000,\"status\":\"ACTIVE\",\"stockQuantity\":50,\"version\":"
                        + version + "}",
                shop.owner(),
                null);
        assertThat(edit.statusCode()).isEqualTo(409);
        assertThat(edit.body()).contains("\"code\":\"product.conflict\"");
        assertThat(stockOf(shop, product)).isEqualTo(9);
    }

    @Test
    void ordersWithTheSameProductsInOppositeOrderNeverDeadlock() throws Exception {
        Shop shop = publishedShop();
        UUID a = product(shop, 100);
        UUID b = product(shop, 100);

        List<Callable<HttpResponse<String>>> sends = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String phone = "07123456" + (30 + i);
            boolean forward = i % 2 == 0;
            sends.add(() -> forward
                    ? order(shop, phone, 2, line(a, null, 1), line(b, null, 1))
                    : order(shop, phone, 2, line(b, null, 1), line(a, null, 1)));
        }
        var responses = together(sends);

        assertThat(countByStatus(responses)).containsExactly(Map.entry(201, 6L));
        assertThat(stockOf(shop, a)).isEqualTo(94);
        assertThat(stockOf(shop, b)).isEqualTo(94);
    }

    @Test
    void cancellingGivesTheStockBackOnceOnly() throws Exception {
        Shop shop = publishedShop();
        UUID product = product(shop, 10);
        UUID orderId = UUID.fromString(json.readTree(
                        order(shop, "0712345641", 3, line(product, null, 3)).body())
                .get("id")
                .asString());
        assertThat(stockOf(shop, product)).isEqualTo(7);

        ShopContext.run(shop.id(), () -> orders.cancel(orderId, CancellationReason.CUSTOMER, Actor.CUSTOMER));

        assertThat(stockOf(shop, product)).isEqualTo(10);
        assertThat(statusOf(orderId)).isEqualTo("RELEASED");
        assertThatThrownBy(() -> ShopContext.run(
                        shop.id(), () -> orders.cancel(orderId, CancellationReason.CUSTOMER, Actor.CUSTOMER)))
                .isInstanceOf(IllegalTransitionException.class);
        ShopContext.run(shop.id(), () -> reservations.release(orderId));
        assertThat(stockOf(shop, product)).isEqualTo(10);
    }

    @Test
    void deliveringConsumesTheReservationSoItCannotBeGivenBack() throws Exception {
        Shop shop = publishedShop();
        UUID product = product(shop, 10);
        UUID orderId = UUID.fromString(json.readTree(
                        order(shop, "0712345651", 1, line(product, null, 1)).body())
                .get("id")
                .asString());

        for (OrderStatus step : List.of(OrderStatus.PREPARING, OrderStatus.SHIPPED, OrderStatus.DELIVERED)) {
            ShopContext.run(shop.id(), () -> orders.changeStatus(orderId, step, Actor.MERCHANT));
        }

        assertThat(statusOf(orderId)).isEqualTo("CONSUMED");
        ShopContext.run(shop.id(), () -> reservations.release(orderId));
        assertThat(stockOf(shop, product)).isEqualTo(9);
    }

    @Test
    void anUnpaidOnlineOrderExpiresGivesTheStockBackAndIsCancelled() throws Exception {
        Shop shop = publishedShop();
        UUID product = product(shop, 10);
        UUID orderId = reserveOnlineOrder(shop, product, 4);
        assertThat(stockOf(shop, product)).isEqualTo(6);

        assertThat(expiry.expireDue()).as("pas encore échue").isZero();
        clock.advance(Duration.ofMinutes(16));
        var first = Executors.newFixedThreadPool(2);
        int expired;
        try {
            var runs = List.of(first.submit(expiry::expireDue), first.submit(expiry::expireDue));
            expired = runs.get(0).get() + runs.get(1).get();
        } finally {
            first.shutdownNow();
        }

        // La base est partagée : d'autres tests ont pu laisser des réservations en ligne, échues elles aussi.
        assertThat(expired).isGreaterThanOrEqualTo(1);
        assertThat(stockOf(shop, product))
                .as("deux exécutions : le stock n'est rendu qu'une fois")
                .isEqualTo(10);
        assertThat(statusOf(orderId)).isEqualTo("EXPIRED");
        assertThat(inShop(shop.id(), () -> orders.get(orderId).getStatus())).isEqualTo(OrderStatus.CANCELLED);
        assertThat(inShop(
                        shop.id(),
                        () -> orders.get(orderId).getHistory().getLast().getReason()))
                .isEqualTo("PAYMENT_EXPIRED");
        assertThat(jdbc.queryForObject("""
                        select count(*) from orders.outbox_events
                        where shop_id = ? and type = 'commerce.order.cancelled' and payload->>'orderId' = ?
                          and payload->>'reason' = 'PAYMENT_EXPIRED'
                        """, Long.class, shop.id(), orderId.toString()))
                .isEqualTo(1);
        assertThat(expiry.expireDue()).isZero();
    }

    @Test
    void theReservedEventIsWrittenForOnlinePaymentOnly() throws Exception {
        Shop shop = publishedShop();
        UUID product = product(shop, 10);
        UUID cashOrder = UUID.fromString(json.readTree(
                        order(shop, "0712345661", 1, line(product, null, 1)).body())
                .get("id")
                .asString());
        UUID onlineOrder = reserveOnlineOrder(shop, product, 1);

        assertThat(reservedEvents(shop, cashOrder)).isZero();
        assertThat(reservedEvents(shop, onlineOrder)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "select payload->>'expiresAt' from catalog.outbox_events where payload->>'orderId' = ?",
                        String.class,
                        onlineOrder.toString()))
                .isNotNull();
        assertThat(jdbc.queryForObject(
                        "select expires_at is null from catalog.stock_reservations where order_id = ?",
                        Boolean.class,
                        cashOrder))
                .isTrue();
    }

    @Test
    void theLinesOfAReservationAreHiddenWithoutTheirShop() throws Exception {
        Shop shop = publishedShop();
        UUID product = product(shop, 10);
        assertThat(order(shop, "0712345671", 1, line(product, null, 1)).statusCode())
                .isEqualTo(201);

        assertThat(jdbc.queryForObject("select count(*) from catalog.stock_reservation_lines", Long.class))
                .as("sans boutique courante, la Row-Level Security cache les lignes")
                .isZero();
        assertThat(inShop(
                        shop.id(),
                        () -> jdbc.queryForObject("select count(*) from catalog.stock_reservation_lines", Long.class)))
                .isEqualTo(1);
    }

    private long reservedEvents(Shop shop, UUID orderId) {
        return jdbc.queryForObject("""
                select count(*) from catalog.outbox_events
                where shop_id = ? and type = 'commerce.stock.reserved' and payload->>'orderId' = ?
                """, Long.class, shop.id(), orderId.toString());
    }

    /** Commande à payer en ligne, réservée comme le fera le paiement : un seul geste, une seule transaction. */
    private UUID reserveOnlineOrder(Shop shop, UUID product, int quantity) {
        return inShop(shop.id(), () -> {
            Order placed = orders.place(newOrder(PaymentMethod.WAVE, product, quantity));
            reservations.reserve(
                    placed.getId(), List.of(new Line(product, null, quantity)), reservations.onlinePaymentHold());
            return placed.getId();
        });
    }

    private NewOrder newOrder(PaymentMethod method, UUID product, int quantity) {
        return new NewOrder(
                "9" + UUID.randomUUID().toString().substring(0, 6),
                method,
                new Customer(null, "+2250700000001", "Awa"),
                List.of(new OrderLine(product, null, "Pagne wax", null, quantity, 5_000)),
                1_500,
                Currency.getInstance("XOF"));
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
