package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ci.butiki.commerce.orders.Order;
import ci.butiki.commerce.orders.Orders;
import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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

/** Création de commande par HTTP avec PostgreSQL et Valkey réels : invité ou connecté, idempotence, numéros. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class PlaceOrderTest {

    private static final String LEGAL = """
            {"sellerName":"Awa Koné","address":"Cocody Riviera 2, Abidjan","email":"awa@example.com",
             "phone":"+2250712345678","taxesIncluded":true}
            """;

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    Orders orders;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transactions;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    /** Une boutique en ligne : un produit à 5 000 FCFA (stock 50), livraison à Cocody à 1 500, paiement à la livraison. */
    private record Shop(String slug, UUID id, String productId) {}

    private Shop publishedShop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "commande-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account), null);
        UUID shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        String owner = tokens.owner(account, shopId);
        String productId = json.readTree(send(
                                "POST",
                                "/shops/" + shopId + "/products",
                                "{\"name\":\"Pagne wax\",\"priceAmount\":5000,\"status\":\"ACTIVE\",\"stockQuantity\":50}",
                                owner,
                                null)
                        .body())
                .get("id")
                .asString();
        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner, null);
        send("PUT", "/shops/" + shopId + "/delivery/options", """
                {"pickup":true,"cashOnDelivery":true,"freeShippingFromAmount":null}
                """, owner, null);
        send("POST", "/shops/" + shopId + "/delivery/zones", """
                {"name":"Abidjan nord","areas":["Cocody"],"feeAmount":1500,"delay":"2 h"}
                """, owner, null);
        TestSubscriptions.activate(jdbc, shopId);
        send("POST", "/shops/" + shopId + "/publish", null, owner, null);
        return new Shop(slug, shopId, productId);
    }

    private String body(Shop shop, UUID cartId, int quantity, long seenPrice, String phone, long expected) {
        return """
                {"shopSlug":"%s","cartId":"%s",
                 "lines":[{"productId":"%s","variantId":null,"quantity":%d,"seenPriceAmount":%d}],
                 "customer":{"name":"Awa K.","phone":"%s"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":"portail bleu"},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":%d,"smsMarketingConsent":false}
                """.formatted(shop.slug(), cartId, shop.productId(), quantity, seenPrice, phone, expected);
    }

    private String standardBody(Shop shop, UUID cartId, String phone) {
        return body(shop, cartId, 2, 5_000, phone, 11_500);
    }

    @Test
    void aGuestOrdersAndAResendReturnsTheSameOrder() throws Exception {
        Shop shop = publishedShop();
        UUID cartId = UUID.randomUUID();
        String cart = "/public/shops/" + shop.slug() + "/carts/" + cartId;
        send("PUT", cart, """
                {"lines":[{"productId":"%s","quantity":2,"seenPriceAmount":5000}]}
                """.formatted(shop.productId()), null, null);
        UUID key = UUID.randomUUID();
        String payload = standardBody(shop, cartId, "07 12 34 56 78");

        var created = send("POST", "/orders", payload, null, key);

        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        JsonNode order = json.readTree(created.body());
        assertThat(order.get("number").asString()).isEqualTo("1001");
        assertThat(order.get("status").asString()).isEqualTo("PENDING_PAYMENT");
        assertThat(order.get("nextAction").asString()).isEqualTo("NONE");
        assertThat(order.get("customer").get("phone").asString()).isEqualTo("+2250712345678");
        assertThat(order.get("subtotalAmount").asLong()).isEqualTo(10_000);
        assertThat(order.get("deliveryAmount").asLong()).isEqualTo(1_500);
        assertThat(order.get("totalAmount").asLong()).isEqualTo(11_500);
        assertThat(order.get("delivery").get("zoneName").asString()).isEqualTo("Abidjan nord");
        assertThat(order.get("delivery").get("landmark").asString()).isEqualTo("portail bleu");
        assertThat(order.get("lines").get(0).get("name").asString()).isEqualTo("Pagne wax");

        // Un seul événement, conforme au contrat, sans le repère du client.
        UUID orderId = UUID.fromString(order.get("id").asString());
        List<String> events = jdbc.queryForList(
                "select payload::text from orders.outbox_events where shop_id = ? and type = 'commerce.order.created'",
                String.class,
                shop.id());
        assertThat(events).hasSize(1);
        JsonNode data = json.readTree(events.getFirst());
        assertThat(data.get("orderId").asString()).isEqualTo(orderId.toString());
        assertThat(data.get("shopName").asString()).isEqualTo("Chez Awa");
        assertThat(data.get("shopSlug").asString()).isEqualTo(shop.slug());
        assertThat(data.get("shopCountry").asString()).isEqualTo("CI");
        assertThat(data.get("merchant").get("phone").asString()).isEqualTo("+2250712345678");
        assertThat(data.get("merchant").get("email").asString()).isEqualTo("awa@example.com");
        assertThat(data.get("delivery").get("district").asString()).isEqualTo("Riviera 2");
        assertThat(events.getFirst()).doesNotContain("portail bleu");
        assertMatchesEventSchema(data);

        // Le panier est vidé une fois la commande enregistrée.
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(json.readTree(
                                        send("GET", cart, null, null, null).body())
                                .get("lines"))
                        .isEmpty());

        var again = send("POST", "/orders", payload, null, key);
        assertThat(again.statusCode()).isEqualTo(200);
        assertThat(again.headers().firstValue("Idempotent-Replayed")).hasValue("true");
        assertThat(json.readTree(again.body()).get("id").asString()).isEqualTo(orderId.toString());

        var other = send(
                "POST",
                "/orders",
                body(shop, cartId, 2, 5_000, "07 12 34 56 78", 11_500).replace("Riviera 2", "Angré"),
                null,
                key);
        assertThat(other.statusCode()).isEqualTo(422);
        assertThat(other.body()).contains("\"code\":\"order.idempotency-key-reused\"");
    }

    @Test
    void theEventCarriesAFingerprintOfTheClientAddressNeverTheAddress() throws Exception {
        Shop shop = publishedShop();
        String ip = "203.0.113.77";
        for (String phone : List.of("07 12 34 56 78", "07 12 34 56 79")) {
            UUID cartId = UUID.randomUUID();
            send(
                    "PUT",
                    "/public/shops/" + shop.slug() + "/carts/" + cartId,
                    """
                    {"lines":[{"productId":"%s","quantity":2,"seenPriceAmount":5000}]}
                    """.formatted(shop.productId()),
                    null,
                    null);
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/orders"))
                    .POST(HttpRequest.BodyPublishers.ofString(standardBody(shop, cartId, phone)))
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .header("X-Client-Ip", ip)
                    .build();
            assertThat(http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode())
                    .isEqualTo(201);
        }

        List<String> events = jdbc.queryForList(
                "select payload::text from orders.outbox_events where shop_id = ? and type = 'commerce.order.created'",
                String.class,
                shop.id());
        assertThat(events).hasSize(2);
        JsonNode first = json.readTree(events.get(0));
        JsonNode second = json.readTree(events.get(1));
        assertThat(first.get("clientIpHash").asString()).matches("[0-9a-f]{64}");
        assertThat(second.get("clientIpHash").asString())
                .isEqualTo(first.get("clientIpHash").asString());
        assertMatchesEventSchema(first);
        assertThat(events).noneMatch(payload -> payload.contains(ip));
    }

    @Test
    void aConnectedCustomerOrderIsLinkedToTheAccountOfTheToken() throws Exception {
        Shop shop = publishedShop();
        UUID account = UUID.randomUUID();

        var created = send(
                "POST",
                "/orders",
                standardBody(shop, UUID.randomUUID(), "0712345601"),
                tokens.customer(account),
                UUID.randomUUID());

        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        UUID orderId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        Order stored = ShopContext.run(shop.id(), () -> orders.get(orderId));
        assertThat(stored.getCustomer().accountId()).isEqualTo(account);
    }

    @Test
    void aBuyerReadsOnlyTheirOwnOrdersAndAddressesInThatShop() throws Exception {
        Shop shop = publishedShop();
        Shop elsewhere = publishedShop();
        UUID account = UUID.randomUUID();
        String buyer = tokens.customer(account);
        String other = tokens.customer(UUID.randomUUID());
        String phone = "0712345610";
        String mine = json.readTree(
                        send("POST", "/orders", standardBody(shop, UUID.randomUUID(), phone), buyer, UUID.randomUUID())
                                .body())
                .get("id")
                .asString();
        // Le même numéro saisi par un autre compte et par un invité : la fiche client les réunit, pas le compte.
        send(
                "POST",
                "/orders",
                standardBody(shop, UUID.randomUUID(), phone).replace("Riviera 2", "Angré"),
                other,
                UUID.randomUUID());
        send(
                "POST",
                "/orders",
                standardBody(shop, UUID.randomUUID(), phone).replace("Riviera 2", "Bonoumin"),
                null,
                UUID.randomUUID());

        var list = send("GET", "/orders/mine?shop=" + shop.slug(), null, buyer, null);

        assertThat(list.statusCode()).as(list.body()).isEqualTo(200);
        assertThat(json.readTree(list.body()).get("totalItems").asLong()).isEqualTo(1);
        assertThat(json.readTree(list.body()).get("items").get(0).get("id").asString())
                .isEqualTo(mine);
        JsonNode addresses = json.readTree(send("GET", "/orders/mine/addresses?shop=" + shop.slug(), null, buyer, null)
                .body());
        assertThat(addresses).hasSize(1);
        assertThat(addresses.get(0).get("district").asString()).isEqualTo("Riviera 2");
        assertThat(send("GET", "/orders/mine/" + mine + "?shop=" + shop.slug(), null, buyer, null)
                        .statusCode())
                .isEqualTo(200);
        assertThat(send("GET", "/orders/mine/" + mine + "?shop=" + shop.slug(), null, other, null)
                        .statusCode())
                .as("la commande d'un autre compte est inconnue")
                .isEqualTo(404);
        assertThat(send("GET", "/orders/mine/" + mine + "?shop=" + elsewhere.slug(), null, buyer, null)
                        .statusCode())
                .isEqualTo(404);
        assertThat(json.readTree(send("GET", "/orders/mine?shop=" + elsewhere.slug(), null, buyer, null)
                                .body())
                        .get("items"))
                .isEmpty();
        assertThat(send("GET", "/orders/mine?shop=" + shop.slug(), null, null, null)
                        .statusCode())
                .isEqualTo(401);
    }

    @Test
    void anInvalidTokenIsRefusedNotTreatedAsAGuest() throws Exception {
        Shop shop = publishedShop();

        var refused = send(
                "POST",
                "/orders",
                standardBody(shop, UUID.randomUUID(), "0712345602"),
                "pas.un.jeton",
                UUID.randomUUID());

        assertThat(refused.statusCode()).isEqualTo(401);
        assertThat(refused.body()).contains("\"code\":\"auth.invalid-token\"");
    }

    @Test
    void aBrowserSessionNeedsTheCsrfTokenButAGuestDoesNot() throws Exception {
        Shop shop = publishedShop();
        String session = tokens.customer(UUID.randomUUID());
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/orders"))
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .header("Cookie", "butiki_access=" + session)
                .POST(HttpRequest.BodyPublishers.ofString(standardBody(shop, UUID.randomUUID(), "0712345603")))
                .build();

        var refused = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("\"code\":\"auth.csrf\"");
    }

    @Test
    void twoSimultaneousSendsWithTheSameKeyCreateOneOrder() throws Exception {
        Shop shop = publishedShop();
        UUID key = UUID.randomUUID();
        String payload = standardBody(shop, UUID.randomUUID(), "0712345604");
        var start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<HttpResponse<String>>> sends = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Callable<HttpResponse<String>> send = () -> {
                    start.await();
                    return send("POST", "/orders", payload, null, key);
                };
                sends.add(executor.submit(send));
            }
            start.countDown();
            Set<Integer> statuses = new HashSet<>();
            Set<String> ids = new HashSet<>();
            for (var send : sends) {
                var response = send.get();
                statuses.add(response.statusCode());
                ids.add(json.readTree(response.body()).get("id").asString());
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 201);
            assertThat(ids).hasSize(1);
        } finally {
            executor.shutdownNow();
        }

        var next =
                send("POST", "/orders", standardBody(shop, UUID.randomUUID(), "0712345604"), null, UUID.randomUUID());
        assertThat(json.readTree(next.body()).get("number").asString())
                .as("l'envoi perdu n'a pas consommé de numéro")
                .isEqualTo("1002");
    }

    @Test
    void numbersFollowEachOtherInEachShop() throws Exception {
        Shop first = publishedShop();
        Shop second = publishedShop();

        List<String> numbers = new ArrayList<>();
        for (Shop shop : List.of(first, first, second)) {
            var response = send(
                    "POST", "/orders", standardBody(shop, UUID.randomUUID(), "0712345605"), null, UUID.randomUUID());
            numbers.add(json.readTree(response.body()).get("number").asString());
        }

        assertThat(numbers).containsExactly("1001", "1002", "1001");
        assertThat(jdbc.queryForObject("select count(*) from orders.order_number_counters", Long.class))
                .as("sans boutique courante, la Row-Level Security cache les compteurs")
                .isZero();
    }

    @Test
    void theSixthOrderOfTheHourFromTheSamePhoneIsRefused() throws Exception {
        Shop shop = publishedShop();
        for (int i = 0; i < 5; i++) {
            var accepted = send(
                    "POST", "/orders", standardBody(shop, UUID.randomUUID(), "0712345606"), null, UUID.randomUUID());
            assertThat(accepted.statusCode()).isEqualTo(201);
        }

        var refused =
                send("POST", "/orders", standardBody(shop, UUID.randomUUID(), "0712345606"), null, UUID.randomUUID());

        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.body()).contains("\"code\":\"order.too-many\"");
        assertThat(Long.parseLong(refused.headers().firstValue("Retry-After").orElseThrow()))
                .isBetween(1L, 3_600L);
    }

    @Test
    void refusesWhatTheCustomerDidNotSee() throws Exception {
        Shop shop = publishedShop();
        UUID cartId = UUID.randomUUID();

        var priceChanged =
                send("POST", "/orders", body(shop, cartId, 2, 4_000, "0712345607", 9_500), null, UUID.randomUUID());
        assertThat(priceChanged.statusCode()).isEqualTo(409);
        JsonNode problem = json.readTree(priceChanged.body());
        assertThat(problem.get("code").asString()).isEqualTo("order.cart-changed");
        assertThat(problem.get("cart").get("lines").get(0).get("status").asString())
                .isEqualTo("PRICE_CHANGED");

        var totalChanged =
                send("POST", "/orders", body(shop, cartId, 2, 5_000, "0712345607", 10_000), null, UUID.randomUUID());
        assertThat(totalChanged.statusCode()).isEqualTo(409);
        assertThat(json.readTree(totalChanged.body()).get("code").asString()).isEqualTo("order.total-changed");
        assertThat(json.readTree(totalChanged.body()).get("payableAmount").asLong())
                .isEqualTo(11_500);

        var outOfStock =
                send("POST", "/orders", body(shop, cartId, 99, 5_000, "0712345607", 496_500), null, UUID.randomUUID());
        assertThat(outOfStock.statusCode()).as("stock de 50").isEqualTo(409);
    }

    @Test
    void aShopWithAReadyAccountSellsWithWaveAndTheCustomerPaysTheFees() throws Exception {
        Shop shop = publishedShop();
        ShopContext.run(
                shop.id(),
                () -> transactions.executeWithoutResult(tx -> jdbc.update(
                        "insert into orders.online_payment_status (shop_id, status, changed_at) values (?, 'READY', now())",
                        shop.id())));
        UUID cartId = UUID.randomUUID();
        String cart = "/public/shops/" + shop.slug() + "/carts/" + cartId;
        send("PUT", cart, """
                {"lines":[{"productId":"%s","quantity":2,"seenPriceAmount":5000}]}
                """.formatted(shop.productId()), null, null);

        var delivery = json.readTree(send("GET", "/public/shops/" + shop.slug() + "/delivery", null, null, null)
                .body());
        assertThat(delivery.get("paymentMethods"))
                .extracting(JsonNode::asString)
                .containsExactly("CASH_ON_DELIVERY", "WAVE");
        assertThat(delivery.get("onlinePayments")
                        .get(0)
                        .get("collectionRateBps")
                        .asInt())
                .isEqualTo(250);
        var options = json.readTree(send("POST", cart + "/validate?area=Cocody", null, null, null)
                        .body())
                .get("paymentOptions");
        assertThat(options.get(1).get("method").asString()).isEqualTo("WAVE");
        assertThat(options.get(1).get("feeAmount").asLong()).isEqualTo(473);
        assertThat(options.get(1).get("payableAmount").asLong()).isEqualTo(11_973);

        String payload = body(shop, cartId, 2, 5_000, "0712345609", 11_973).replace("CASH_ON_DELIVERY", "WAVE");
        UUID key = UUID.randomUUID();
        var created = send("POST", "/orders", payload, null, key);

        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        JsonNode order = json.readTree(created.body());
        assertThat(order.get("status").asString()).isEqualTo("PENDING_PAYMENT");
        assertThat(order.get("nextAction").asString()).isEqualTo("PAY");
        assertThat(order.get("totalAmount").asLong()).isEqualTo(11_500);
        assertThat(order.get("paymentFeeAmount").asLong()).isEqualTo(473);
        assertThat(order.get("payableAmount").asLong()).isEqualTo(11_973);
        String paymentToken = order.get("paymentToken").asString();
        assertThat(paymentToken).matches("[A-Za-z0-9_-]{22}\\.[A-Za-z0-9_-]{22}");

        UUID orderId = UUID.fromString(order.get("id").asString());
        JsonNode data = json.readTree(jdbc.queryForObject(
                "select payload::text from orders.outbox_events"
                        + " where shop_id = ? and type = 'commerce.order.awaiting-payment'",
                String.class,
                shop.id()));
        assertThat(data.get("orderId").asString()).isEqualTo(orderId.toString());
        assertThat(data.get("merchantAmount").asLong()).isEqualTo(11_500);
        assertThat(data.get("grossAmount").asLong()).isEqualTo(11_973);
        assertThat(data.get("shopHost").asString()).isEqualTo(shop.slug() + ".butiki.ci");
        JsonNode schema = json.readTree(Files.readString(
                Path.of("..", "..", "..", "contracts", "events", "commerce.order.awaiting-payment.v1.json")));
        assertThat(data.propertyNames())
                .containsExactlyInAnyOrderElementsOf(schema.get("properties").propertyNames());

        ShopContext.run(
                shop.id(),
                () -> transactions.executeWithoutResult(tx -> {
                    assertThat(jdbc.queryForObject(
                                    "select payable_amount - payment_fee_amount from orders.orders where id = ?",
                                    Long.class,
                                    orderId))
                            .isEqualTo(11_500);
                    // Stock gardé un quart d'heure, jusqu'à l'échéance annoncée à Paiements.
                    assertThat(jdbc.queryForObject(
                                            "select expires_at from catalog.stock_reservations where order_id = ?",
                                            java.sql.Timestamp.class,
                                            orderId)
                                    .toInstant())
                            .isCloseTo(
                                    java.time.Instant.parse(
                                            data.get("expiresAt").asString()),
                                    org.assertj.core.api.Assertions.within(1, java.time.temporal.ChronoUnit.MILLIS));
                }));

        var again = json.readTree(send("POST", "/orders", payload, null, key).body());
        assertThat(again.get("paymentToken").asString()).isEqualTo(paymentToken);
    }

    @Test
    void refusesInvalidRequestsWithAStableCode() throws Exception {
        Shop shop = publishedShop();
        String payload = standardBody(shop, UUID.randomUUID(), "0712345608");

        var noKey = send("POST", "/orders", payload, null, null);
        assertThat(noKey.statusCode()).isEqualTo(400);
        assertThat(noKey.body()).contains("\"code\":\"order.idempotency-key-missing\"");

        var landline =
                send("POST", "/orders", payload.replace("0712345608", "27 21 23 45 67"), null, UUID.randomUUID());
        assertThat(landline.statusCode()).isEqualTo(400);
        assertThat(landline.body()).contains("\"code\":\"order.invalid\"").contains("customer.phone");

        var area = send("POST", "/orders", payload.replace("\"Cocody\"", "\"Yopougon\""), null, UUID.randomUUID());
        assertThat(area.statusCode()).isEqualTo(400);
        assertThat(area.body()).contains("\"code\":\"delivery.unknown-area\"");

        var online = send("POST", "/orders", payload.replace("CASH_ON_DELIVERY", "WAVE"), null, UUID.randomUUID());
        assertThat(online.statusCode()).isEqualTo(422);
        assertThat(online.body()).contains("\"code\":\"order.payment-method-unavailable\"");

        var unknownShop = send("POST", "/orders", payload.replace(shop.slug(), "inconnue"), null, UUID.randomUUID());
        assertThat(unknownShop.statusCode()).isEqualTo(404);
        assertThat(unknownShop.body()).contains("\"code\":\"shop.not-found\"");

        var unreadable = send("POST", "/orders", "{", null, UUID.randomUUID());
        assertThat(unreadable.statusCode()).isEqualTo(400);
        assertThat(unreadable.body()).contains("\"code\":\"order.invalid\"");
    }

    @Test
    void theStorefrontLearnsWhichPaymentMethodsAreOffered() throws Exception {
        Shop shop = publishedShop();

        var delivery = send("GET", "/public/shops/" + shop.slug() + "/delivery", null, null, null);

        assertThat(json.readTree(delivery.body()).get("paymentMethods"))
                .extracting(JsonNode::asString)
                .containsExactly("CASH_ON_DELIVERY");
    }

    /** Pas de bibliothèque de schéma JSON ici : champs obligatoires et propriétés inconnues, au premier et second niveau. */
    private void assertMatchesEventSchema(JsonNode data) throws Exception {
        Path file = Path.of("..", "..", "..", "contracts", "events", "commerce.order.created.v1.json");
        JsonNode schema = json.readTree(Files.readString(file));
        for (JsonNode required : schema.get("required")) {
            assertThat(data.has(required.asString()))
                    .as("champ obligatoire " + required.asString())
                    .isTrue();
        }
        for (String field : data.propertyNames()) {
            assertThat(schema.get("properties").has(field))
                    .as("propriété " + field)
                    .isTrue();
        }
        if (data.has("clientIpHash")) {
            assertThat(data.get("clientIpHash").asString())
                    .matches(schema.get("properties")
                            .get("clientIpHash")
                            .get("pattern")
                            .asString());
        }
        JsonNode deliverySchema = schema.get("properties").get("delivery");
        for (JsonNode required : deliverySchema.get("required")) {
            assertThat(data.get("delivery").has(required.asString())).isTrue();
        }
        for (String field : data.get("delivery").propertyNames()) {
            assertThat(deliverySchema.get("properties").has(field))
                    .as("delivery." + field)
                    .isTrue();
        }
    }

    @Test
    void theTrackingLinkShowsTheProgressWithoutAnyPersonalData() throws Exception {
        Shop shop = publishedShop();
        UUID key = UUID.randomUUID();
        String payload = standardBody(shop, UUID.randomUUID(), "07 12 34 56 79");

        var created = send("POST", "/orders", payload, null, key);

        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        JsonNode order = json.readTree(created.body());
        String token = order.get("trackingToken").asString();
        assertThat(token).matches("[A-Za-z0-9_-]{43}");
        // La base ne garde que l'empreinte : le jeton en clair n'y est nulle part.
        assertThat(jdbc.queryForObject(
                        "select count(*) from orders.order_tracking where token_hash = ?", Integer.class, token))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "select count(*) from orders.order_tracking where shop_id = ? and token_hash = ?",
                        Integer.class,
                        shop.id(),
                        sha256(token)))
                .isEqualTo(1);

        // Sans aucune connexion, par le chemin public.
        var tracked = send("GET", "/public/tracking/" + token, null, null, null);

        assertThat(tracked.statusCode()).as(tracked.body()).isEqualTo(200);
        assertThat(tracked.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        JsonNode view = json.readTree(tracked.body());
        assertThat(view.get("number").asString()).isEqualTo("1001");
        assertThat(view.get("status").asString()).isEqualTo("PENDING_PAYMENT");
        assertThat(view.get("history")).hasSize(1);
        assertThat(view.get("shopName").asString()).isEqualTo("Chez Awa");
        assertThat(view.get("shopSlug").asString()).isEqualTo(shop.slug());
        assertThat(view.get("itemCount").asInt()).isEqualTo(2);
        assertThat(view.get("items").get(0).get("name").asString()).isEqualTo("Pagne wax");
        assertThat(view.get("totalAmount").asLong()).isEqualTo(11_500);
        assertThat(view.get("currency").asString()).isEqualTo("XOF");
        assertThat(view.get("deliveryMethod").asString()).isEqualTo("HOME");
        assertThat(tracked.body())
                .doesNotContain("Awa K.")
                .doesNotContain("0712345679")
                .doesNotContain("Cocody")
                .doesNotContain("Riviera")
                .doesNotContain("portail bleu")
                .doesNotContain(order.get("id").asString());

        // Le code court envoyé par message ouvre le même suivi.
        assertThat(jdbc.update(
                        "update orders.order_tracking set code_hash = ? where shop_id = ? and code_hash is not null",
                        sha256("AbCd1234EfGh"),
                        shop.id()))
                .isEqualTo(1);
        var byCode = send("GET", "/public/tracking/AbCd1234EfGh", null, null, null);
        assertThat(byCode.statusCode()).as(byCode.body()).isEqualTo(200);
        assertThat(json.readTree(byCode.body()).get("number").asString()).isEqualTo("1001");

        // Un renvoi de la même clé rend la commande sans redonner le jeton, et n'en crée pas un second.
        var again = send("POST", "/orders", payload, null, key);
        assertThat(again.statusCode()).isEqualTo(200);
        assertThat(json.readTree(again.body()).has("trackingToken"))
                .as("jeton non redonné")
                .isFalse();
        assertThat(jdbc.queryForObject(
                        "select count(*) from orders.order_tracking where shop_id = ?", Integer.class, shop.id()))
                .isEqualTo(1);
    }

    @Test
    void anUnknownOrMalformedTokenGetsTheSame404AndTooManyMissesAreSlowedDown() throws Exception {
        String ip = "203.0.113." + (1 + new java.util.Random().nextInt(250));
        String unknown = "A".repeat(43);

        var a = trackingFrom(ip, unknown);
        var b = trackingFrom(ip, "pas-un-jeton");
        var c = trackingFrom(ip, "' OR 1=1 --".replace(" ", "%20"));

        assertThat(List.of(a.statusCode(), b.statusCode(), c.statusCode())).containsOnly(404);
        assertThat(b.body()).isEqualTo(a.body());
        assertThat(c.body()).isEqualTo(a.body());

        for (int i = 0; i < 17; i++) {
            assertThat(trackingFrom(ip, unknown).statusCode()).isEqualTo(404);
        }
        var blocked = trackingFrom(ip, unknown);
        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.headers().firstValue("Retry-After")).isPresent();
        assertThat(blocked.body()).contains("\"code\":\"tracking.too-many\"");
        // Une autre adresse n'est pas touchée.
        assertThat(trackingFrom("198.51.100.77", unknown).statusCode()).isEqualTo(404);
    }

    private HttpResponse<String> trackingFrom(String ip, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/public/tracking/" + token))
                .header("X-Client-Ip", ip)
                .GET()
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static String sha256(String value) throws Exception {
        return java.util.HexFormat.of()
                .formatHex(java.security.MessageDigest.getInstance("SHA-256")
                        .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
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
