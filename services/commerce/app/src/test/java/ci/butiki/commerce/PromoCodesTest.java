package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.orders.Actor;
import ci.butiki.commerce.orders.CancellationReason;
import ci.butiki.commerce.orders.Orders;
import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;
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

/**
 * Codes promo par HTTP avec PostgreSQL et Valkey réels : gestion par le commerçant, remise au panier et à la
 * commande, refus, plafonds sous concurrence, restitution à l'annulation, isolation entre boutiques.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class PromoCodesTest {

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
    Orders orders;

    @Autowired
    TransactionTemplate transactions;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    /** Une boutique en ligne : produit à 5 000 (stock 500), Cocody à 1 500, livraison offerte dès 10 000 d'articles. */
    private record Shop(String slug, UUID id, String productId, String owner) {
        String promoCodes() {
            return "/shops/" + id + "/promo-codes";
        }
    }

    private Shop publishedShop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "promo-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account), null, null);
        UUID shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        String owner = tokens.owner(account, shopId);
        String productId = json.readTree(send(
                                "POST",
                                "/shops/" + shopId + "/products",
                                "{\"name\":\"Pagne wax\",\"priceAmount\":5000,\"status\":\"ACTIVE\",\"stockQuantity\":500}",
                                owner,
                                null,
                                null)
                        .body())
                .get("id")
                .asString();
        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner, null, null);
        send("PUT", "/shops/" + shopId + "/delivery/options", """
                {"pickup":true,"cashOnDelivery":true,"freeShippingFromAmount":10000}
                """, owner, null, null);
        send("POST", "/shops/" + shopId + "/delivery/zones", """
                {"name":"Abidjan nord","areas":["Cocody"],"feeAmount":1500,"delay":"2 h"}
                """, owner, null, null);
        TestSubscriptions.activate(jdbc, shopId);
        send("POST", "/shops/" + shopId + "/publish", null, owner, null, null);
        return new Shop(slug, shopId, productId, owner);
    }

    private JsonNode createCode(Shop shop, String body) throws Exception {
        var response = send("POST", shop.promoCodes(), body, shop.owner(), null, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return json.readTree(response.body());
    }

    @Test
    void theMerchantManagesHisCodes() throws Exception {
        Shop shop = publishedShop();

        var created = send("POST", shop.promoCodes(), """
                {"code":" bienvenue10 ","kind":"PERCENT","percentOff":10,"currency":"EUR","maxUses":100}
                """, shop.owner(), null, null);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        JsonNode code = json.readTree(created.body());
        String id = code.get("id").asString();
        assertThat(created.headers().firstValue("Location")).hasValue(shop.promoCodes() + "/" + id);
        assertThat(code.get("code").asString()).isEqualTo("BIENVENUE10");
        // La devise est celle de la boutique, jamais celle de la demande.
        assertThat(code.get("currency").asString()).isEqualTo("XOF");
        assertThat(code.get("usedCount").asInt()).isZero();
        assertThat(code.get("active").asBoolean()).isTrue();
        assertThat(code.get("status").asString()).isEqualTo("ACTIVE");
        assertThat(code.get("version").asLong()).isZero();

        var taken = send(
                "POST",
                shop.promoCodes(),
                "{\"code\":\"bienvenue10\",\"kind\":\"FIXED\",\"amountOff\":500}",
                shop.owner(),
                null,
                null);
        assertThat(taken.statusCode()).isEqualTo(409);
        assertThat(taken.body()).contains("\"code\":\"promo.code-taken\"");

        var invalid = send("POST", shop.promoCodes(), """
                {"code":"a!","kind":"PERCENT","percentOff":0,"minOrderAmount":-1}
                """, shop.owner(), null, null);
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(invalid.body()).contains("\"code\":\"promo.invalid\"", "\"code\"", "percentOff", "minOrderAmount");

        var unknownKind =
                send("POST", shop.promoCodes(), "{\"code\":\"ABC\",\"kind\":\"GIFT\"}", shop.owner(), null, null);
        assertThat(unknownKind.statusCode()).isEqualTo(400);
        assertThat(unknownKind.body()).contains("promo.invalid");

        JsonNode fixed =
                createCode(shop, "{\"code\":\"FIXE-500\",\"kind\":\"FIXED\",\"amountOff\":500,\"active\":false}");
        String fixedId = fixed.get("id").asString();
        assertThat(fixed.get("status").asString()).isEqualTo("INACTIVE");
        JsonNode later = createCode(shop, """
                {"code":"PLUS-TARD","kind":"FIXED","amountOff":500,"startsAt":"2099-01-01T00:00:00Z"}
                """);
        assertThat(later.get("status").asString()).isEqualTo("SCHEDULED");

        assertThat(codesOf(shop, "")).containsExactlyInAnyOrder("BIENVENUE10", "FIXE-500", "PLUS-TARD");
        assertThat(codesOf(shop, "?status=active")).containsExactly("BIENVENUE10");
        assertThat(codesOf(shop, "?status=inactive")).containsExactly("FIXE-500");
        assertThat(codesOf(shop, "?status=scheduled")).containsExactly("PLUS-TARD");
        assertThat(codesOf(shop, "?status=expired")).isEmpty();
        var badStatus = send("GET", shop.promoCodes() + "?status=bogus", null, shop.owner(), null, null);
        assertThat(badStatus.statusCode()).isEqualTo(400);

        // Modification avec la version lue ; une seconde avec la même version est refusée.
        String update = "{\"code\":\"BIENVENUE10\",\"kind\":\"PERCENT\",\"percentOff\":20,\"maxUses\":100}";
        var updated = send("PUT", shop.promoCodes() + "/" + id, update, shop.owner(), "\"0\"", null);
        assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
        assertThat(json.readTree(updated.body()).get("percentOff").asInt()).isEqualTo(20);
        assertThat(json.readTree(updated.body()).get("version").asLong()).isEqualTo(1);
        assertThat(updated.headers().firstValue("ETag")).hasValue("\"1\"");
        var stale = send("PUT", shop.promoCodes() + "/" + id, update, shop.owner(), "\"0\"", null);
        assertThat(stale.statusCode()).isEqualTo(409);
        assertThat(stale.body()).contains("\"code\":\"promo.conflict\"");
        var withoutVersion = send("PUT", shop.promoCodes() + "/" + id, update, shop.owner(), null, null);
        assertThat(withoutVersion.statusCode()).isEqualTo(400);
        assertThat(withoutVersion.body()).contains("promo.invalid", "If-Match");
        var renamedToTaken = send(
                "PUT",
                shop.promoCodes() + "/" + id,
                "{\"code\":\"FIXE-500\",\"kind\":\"PERCENT\",\"percentOff\":20}",
                shop.owner(),
                "1",
                null);
        assertThat(renamedToTaken.statusCode()).isEqualTo(409);
        assertThat(renamedToTaken.body()).contains("promo.code-taken");

        var activated = send("POST", shop.promoCodes() + "/" + fixedId + "/activate", null, shop.owner(), null, null);
        assertThat(json.readTree(activated.body()).get("status").asString()).isEqualTo("ACTIVE");
        var deactivated =
                send("POST", shop.promoCodes() + "/" + fixedId + "/deactivate", null, shop.owner(), null, null);
        assertThat(json.readTree(deactivated.body()).get("active").asBoolean()).isFalse();

        // Une autre boutique ne voit rien de ces codes.
        UUID other = UUID.randomUUID();
        String otherOwner = tokens.owner(UUID.randomUUID(), other);
        var foreignList = send("GET", "/shops/" + other + "/promo-codes", null, otherOwner, null, null);
        assertThat(json.readTree(foreignList.body())).isEmpty();
        var foreignUpdate = send("PUT", "/shops/" + other + "/promo-codes/" + id, update, otherOwner, "1", null);
        assertThat(foreignUpdate.statusCode()).isEqualTo(404);
        assertThat(foreignUpdate.body()).contains("promo.not-found");
        for (String action : new String[] {"/activate", "/deactivate"}) {
            assertThat(send("POST", "/shops/" + other + "/promo-codes/" + id + action, null, otherOwner, null, null)
                            .statusCode())
                    .as(action)
                    .isEqualTo(404);
        }
        assertThat(send("DELETE", "/shops/" + other + "/promo-codes/" + id, null, otherOwner, null, null)
                        .statusCode())
                .isEqualTo(404);

        // Un code qui n'a jamais servi se supprime.
        assertThat(send("DELETE", shop.promoCodes() + "/" + fixedId, null, shop.owner(), null, null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(send("DELETE", shop.promoCodes() + "/" + fixedId, null, shop.owner(), null, null)
                        .statusCode())
                .isEqualTo(404);
    }

    @Test
    void theCartShowsTheDiscountOrWhyTheCodeIsRefused() throws Exception {
        Shop shop = publishedShop();
        createCode(shop, "{\"code\":\"DIX\",\"kind\":\"PERCENT\",\"percentOff\":10}");
        createCode(shop, "{\"code\":\"GROS\",\"kind\":\"FIXED\",\"amountOff\":1000,\"minOrderAmount\":30000}");
        createCode(shop, "{\"code\":\"ETEINT\",\"kind\":\"FIXED\",\"amountOff\":1000,\"active\":false}");
        createCode(
                shop,
                "{\"code\":\"BIENTOT\",\"kind\":\"FIXED\",\"amountOff\":1000,\"startsAt\":\"2099-01-01T00:00:00Z\"}");
        String cart = "/public/shops/" + shop.slug() + "/carts/" + UUID.randomUUID();
        send("PUT", cart, """
                {"lines":[{"productId":"%s","quantity":2,"seenPriceAmount":5000}]}
                """.formatted(shop.productId()), null, null, null);
        String ip = "10.1.0.1";

        // Sans code : 10 000 d'articles, livraison offerte.
        JsonNode plain = get(cart + "?area=Cocody", ip);
        assertThat(plain.get("payableAmount").asLong()).isEqualTo(10_000);
        assertThat(plain.get("discount").isNull()).isTrue();
        assertThat(plain.get("promoProblem").isNull()).isTrue();

        // Avec la remise, les articles passent sous le seuil de livraison offerte : elle est évaluée après remise.
        JsonNode discounted = get(cart + "?area=Cocody&promo=dix", ip);
        assertThat(discounted.get("totalAmount").asLong()).isEqualTo(10_000);
        assertThat(discounted.get("discountAmount").asLong()).isEqualTo(1_000);
        assertThat(discounted.get("discount").get("code").asString()).isEqualTo("DIX");
        assertThat(discounted.get("discount").get("kind").asString()).isEqualTo("PERCENT");
        assertThat(discounted.get("discount").get("percentOff").asInt()).isEqualTo(10);
        assertThat(discounted.get("delivery").get("feeAmount").asLong()).isEqualTo(1_500);
        assertThat(discounted.get("delivery").get("free").asBoolean()).isFalse();
        assertThat(discounted.get("payableAmount").asLong()).isEqualTo(10_500);
        assertThat(discounted.get("promoProblem").isNull()).isTrue();

        // Un code refusé ne fait pas échouer le panier.
        JsonNode minimum = get(cart + "?area=Cocody&promo=GROS", ip);
        assertThat(minimum.get("promoProblem").get("reason").asString()).isEqualTo("min-not-reached");
        assertThat(minimum.get("promoProblem").get("minOrderAmount").asLong()).isEqualTo(30_000);
        assertThat(minimum.get("discountAmount").asLong()).isZero();
        assertThat(minimum.get("payableAmount").asLong()).isEqualTo(10_000);

        // Inconnu, désactivé ou mal écrit : la même réponse.
        for (String refused : List.of("NEXISTEPAS", "ETEINT", "a!")) {
            JsonNode unknown = get(cart + "?promo=" + refused.replace("!", "%21"), ip);
            assertThat(unknown.get("promoProblem").toString()).isEqualTo("{\"reason\":\"invalid\"}");
        }
        assertThat(get(cart + "?promo=BIENTOT", ip)
                        .get("promoProblem")
                        .get("reason")
                        .asString())
                .isEqualTo("not-started");

        // La validation calcule les options de paiement sur le prix après remise.
        var validated = send("POST", cart + "/validate?area=Cocody&promo=DIX", null, null, null, ip);
        assertThat(validated.statusCode()).isEqualTo(200);
        JsonNode options = json.readTree(validated.body());
        assertThat(options.get("payableAmount").asLong()).isEqualTo(10_500);
        assertThat(options.get("paymentOptions").get(0).get("payableAmount").asLong())
                .isEqualTo(10_500);
    }

    @Test
    void tooManyDifferentCodesFromOneAddressAreRefused() throws Exception {
        Shop shop = publishedShop();
        String cart = "/public/shops/" + shop.slug() + "/carts/" + UUID.randomUUID();
        send("PUT", cart, """
                {"lines":[{"productId":"%s","quantity":1,"seenPriceAmount":5000}]}
                """.formatted(shop.productId()), null, null, null);
        String ip = "10.2.0." + (int) (Math.random() * 200 + 1);

        for (int i = 1; i <= 10; i++) {
            assertThat(send("GET", cart + "?promo=ESSAI-" + i, null, null, null, ip)
                            .statusCode())
                    .isEqualTo(200);
        }
        // Le même code, rechargé, ne compte pas.
        assertThat(send("GET", cart + "?promo=ESSAI-1", null, null, null, ip).statusCode())
                .isEqualTo(200);

        var refused = send("GET", cart + "?promo=ESSAI-11", null, null, null, ip);
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.body()).contains("\"code\":\"promo.too-many\"");
        assertThat(refused.headers().firstValue("Retry-After")).isPresent();
        // Une autre adresse n'est pas gênée.
        assertThat(send("GET", cart + "?promo=ESSAI-11", null, null, null, "10.3.0.1")
                        .statusCode())
                .isEqualTo(200);
    }

    @Test
    void anOrderPaysTheDiscountedPriceAndTheCodeBecomesUndeletable() throws Exception {
        Shop shop = publishedShop();
        JsonNode code = createCode(shop, "{\"code\":\"DIX\",\"kind\":\"PERCENT\",\"percentOff\":10}");
        String codeId = code.get("id").asString();
        createCode(shop, "{\"code\":\"GROS\",\"kind\":\"FIXED\",\"amountOff\":1000,\"minOrderAmount\":30000}");

        // 10 000 d'articles - 1 000 de remise + 1 500 de livraison (plus offerte : 9 000 < 10 000).
        var wrongTotal = order(shop, "0712345601", "dix", 11_500);
        assertThat(wrongTotal.statusCode()).isEqualTo(409);
        assertThat(wrongTotal.body()).contains("\"code\":\"order.total-changed\"", "\"payableAmount\":10500");

        var created = order(shop, "0712345601", " dix ", 10_500);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        JsonNode placed = json.readTree(created.body());
        assertThat(placed.get("subtotalAmount").asLong()).isEqualTo(10_000);
        assertThat(placed.get("discountAmount").asLong()).isEqualTo(1_000);
        assertThat(placed.get("promoCode").asString()).isEqualTo("DIX");
        assertThat(placed.get("deliveryAmount").asLong()).isEqualTo(1_500);
        assertThat(placed.get("totalAmount").asLong()).isEqualTo(10_500);
        assertThat(placed.get("payableAmount").asLong()).isEqualTo(10_500);
        assertThat(usedCount(shop, codeId)).isEqualTo(1);

        // L'événement porte la remise, dans le contrat.
        UUID orderId = UUID.fromString(placed.get("id").asString());
        JsonNode event = json.readTree(jdbc.queryForObject("""
                select payload::text from orders.outbox_events
                where shop_id = ? and type = 'commerce.order.created' and payload ->> 'orderId' = ?
                """, String.class, shop.id(), orderId.toString()));
        assertThat(event.get("discountAmount").asLong()).isEqualTo(1_000);
        assertThat(event.get("promoCode").asString()).isEqualTo("DIX");
        assertThat(event.get("totalAmount").asLong()).isEqualTo(10_500);
        assertEventFollowsContract(event);

        // Le commerçant voit la remise dans la commande.
        JsonNode detail =
                json.readTree(send("GET", "/shops/" + shop.id() + "/orders/" + orderId, null, shop.owner(), null, null)
                        .body());
        assertThat(detail.get("discountAmount").asLong()).isEqualTo(1_000);
        assertThat(detail.get("promoCode").asString()).isEqualTo("DIX");
        JsonNode list = json.readTree(send("GET", "/shops/" + shop.id() + "/orders", null, shop.owner(), null, null)
                .body());
        assertThat(list.get("items").get(0).get("discountAmount").asLong()).isEqualTo(1_000);

        // Refus à la commande : motif, panier sans remise, aucune commande.
        var refused = order(shop, "0712345602", "GROS", 11_500);
        assertThat(refused.statusCode()).isEqualTo(409);
        JsonNode problem = json.readTree(refused.body());
        assertThat(problem.get("code").asString()).isEqualTo("promo.rejected");
        assertThat(problem.get("reason").asString()).isEqualTo("min-not-reached");
        assertThat(problem.get("minOrderAmount").asLong()).isEqualTo(30_000);
        assertThat(problem.get("cart").get("discountAmount").asLong()).isZero();
        assertThat(problem.get("cart").get("payableAmount").asLong()).isEqualTo(10_000);
        var unknown = order(shop, "0712345602", "NEXISTEPAS", 10_000);
        assertThat(json.readTree(unknown.body()).get("reason").asString()).isEqualTo("invalid");

        // Il a servi : il ne se supprime plus et ne change plus de nom, mais se règle et se désactive.
        var delete = send("DELETE", shop.promoCodes() + "/" + codeId, null, shop.owner(), null, null);
        assertThat(delete.statusCode()).isEqualTo(409);
        assertThat(delete.body()).contains("\"code\":\"promo.in-use\"");
        var rename = send(
                "PUT",
                shop.promoCodes() + "/" + codeId,
                "{\"code\":\"AUTRE\",\"kind\":\"PERCENT\",\"percentOff\":10}",
                shop.owner(),
                "0",
                null);
        assertThat(rename.statusCode()).isEqualTo(409);
        assertThat(rename.body()).contains("promo.in-use");
        var retune = send(
                "PUT",
                shop.promoCodes() + "/" + codeId,
                "{\"code\":\"DIX\",\"kind\":\"PERCENT\",\"percentOff\":15}",
                shop.owner(),
                "0",
                null);
        assertThat(retune.statusCode()).as(retune.body()).isEqualTo(200);
        assertThat(json.readTree(retune.body()).get("usedCount").asInt()).isEqualTo(1);
        var off = send("POST", shop.promoCodes() + "/" + codeId + "/deactivate", null, shop.owner(), null, null);
        assertThat(json.readTree(off.body()).get("status").asString()).isEqualTo("INACTIVE");
        assertThat(json.readTree(order(shop, "0712345603", "DIX", 10_000).body())
                        .get("reason")
                        .asString())
                .isEqualTo("invalid");
    }

    @Test
    void onlyOneOfManySimultaneousOrdersGetsTheLastUse() throws Exception {
        Shop shop = publishedShop();
        String codeId = createCode(shop, "{\"code\":\"UNIQUE\",\"kind\":\"FIXED\",\"amountOff\":1000,\"maxUses\":1}")
                .get("id")
                .asString();
        int attempts = 8;

        List<HttpResponse<String>> responses =
                inParallel(attempts, i -> order(shop, "07123457" + String.format("%02d", i), "UNIQUE", 10_500));

        assertThat(responses.stream().filter(r -> r.statusCode() == 201).count())
                .isEqualTo(1);
        List<HttpResponse<String>> refused =
                responses.stream().filter(r -> r.statusCode() != 201).toList();
        assertThat(refused).hasSize(attempts - 1);
        for (var response : refused) {
            assertThat(response.statusCode()).as(response.body()).isEqualTo(409);
            JsonNode problem = json.readTree(response.body());
            assertThat(problem.get("code").asString()).isEqualTo("promo.rejected");
            assertThat(problem.get("reason").asString()).isEqualTo("exhausted");
        }
        assertThat(usedCount(shop, codeId)).isEqualTo(1);
        assertThat(asShop(
                        shop,
                        () -> jdbc.queryForObject(
                                "select count(*) from orders.orders where shop_id = ? and promo_code = 'UNIQUE'",
                                Integer.class,
                                shop.id())))
                .isEqualTo(1);
        // Les commandes refusées n'ont rien laissé.
        assertThat(asShop(
                        shop,
                        () -> jdbc.queryForObject(
                                "select count(*) from orders.orders where shop_id = ?", Integer.class, shop.id())))
                .isEqualTo(1);
    }

    @Test
    void theCapPerCustomerHoldsForSimultaneousOrdersOfTheSamePhone() throws Exception {
        Shop shop = publishedShop();
        String codeId = createCode(
                        shop, "{\"code\":\"UNEFOIS\",\"kind\":\"FIXED\",\"amountOff\":1000,\"maxUsesPerCustomer\":1}")
                .get("id")
                .asString();

        List<HttpResponse<String>> responses = inParallel(2, i -> order(shop, "0712345678", "UNEFOIS", 10_500));

        assertThat(responses.stream().map(HttpResponse::statusCode)).containsExactlyInAnyOrder(201, 409);
        HttpResponse<String> refused = responses.stream()
                .filter(r -> r.statusCode() == 409)
                .findFirst()
                .orElseThrow();
        assertThat(json.readTree(refused.body()).get("reason").asString()).isEqualTo("customer-limit");
        assertThat(usedCount(shop, codeId)).isEqualTo(1);
        // Un autre client peut l'utiliser.
        assertThat(order(shop, "0712345679", "UNEFOIS", 10_500).statusCode()).isEqualTo(201);
    }

    @Test
    void aCancellationGivesTheUseBackOnlyOnce() throws Exception {
        Shop shop = publishedShop();
        String codeId = createCode(
                        shop,
                        "{\"code\":\"UNIQUE\",\"kind\":\"FIXED\",\"amountOff\":1000,\"maxUses\":2,\"maxUsesPerCustomer\":1}")
                .get("id")
                .asString();
        UUID first = UUID.fromString(
                json.readTree(order(shop, "0712345601", "UNIQUE", 10_500).body())
                        .get("id")
                        .asString());
        UUID second = UUID.fromString(
                json.readTree(order(shop, "0712345602", "UNIQUE", 10_500).body())
                        .get("id")
                        .asString());
        assertThat(usedCount(shop, codeId)).isEqualTo(2);
        assertThat(json.readTree(order(shop, "0712345603", "UNIQUE", 10_500).body())
                        .get("reason")
                        .asString())
                .isEqualTo("exhausted");

        // Annulation par le commerçant, redemandée : l'utilisation n'est rendue qu'une fois.
        var cancel = send(
                "POST",
                "/shops/" + shop.id() + "/orders/" + first + "/status",
                "{\"status\":\"CANCELLED\"}",
                shop.owner(),
                null,
                null);
        assertThat(cancel.statusCode()).as(cancel.body()).isEqualTo(200);
        send(
                "POST",
                "/shops/" + shop.id() + "/orders/" + first + "/status",
                "{\"status\":\"CANCELLED\"}",
                shop.owner(),
                null,
                null);
        assertThat(usedCount(shop, codeId)).isEqualTo(1);

        // Expiration d'une commande non payée : même chemin, l'utilisation est rendue.
        ShopContext.run(shop.id(), () -> orders.cancel(second, CancellationReason.PAYMENT_EXPIRED, Actor.SYSTEM));
        assertThat(usedCount(shop, codeId)).isZero();

        // Le client dont la commande est annulée peut de nouveau utiliser le code.
        assertThat(order(shop, "0712345601", "UNIQUE", 10_500).statusCode()).isEqualTo(201);
        assertThat(usedCount(shop, codeId)).isEqualTo(1);
    }

    private List<String> codesOf(Shop shop, String query) throws Exception {
        var response = send("GET", shop.promoCodes() + query, null, shop.owner(), null, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        List<String> codes = new ArrayList<>();
        json.readTree(response.body())
                .forEach(node -> codes.add(node.get("code").asString()));
        return codes;
    }

    /** Lecture sous la boutique : sans elle, la Row-Level Security ne laisse voir aucune ligne. */
    private <T> T asShop(Shop shop, Supplier<T> read) {
        return ShopContext.run(shop.id(), () -> transactions.execute(tx -> read.get()));
    }

    private int usedCount(Shop shop, String codeId) {
        return asShop(
                shop,
                () -> jdbc.queryForObject(
                        "select used_count from orders.promo_codes where id = ?::uuid", Integer.class, codeId));
    }

    private JsonNode get(String path, String ip) throws Exception {
        var response = send("GET", path, null, null, null, ip);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json.readTree(response.body());
    }

    /** Commande de deux pagnes (10 000) livrée à Cocody, payée à la livraison. */
    private HttpResponse<String> order(Shop shop, String phone, String promoCode, long expected) throws Exception {
        String body = """
                {"shopSlug":"%s","cartId":"%s",
                 "lines":[{"productId":"%s","variantId":null,"quantity":2,"seenPriceAmount":5000}],
                 "customer":{"name":"Awa K.","phone":"%s"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":"portail bleu"},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":%d,"smsMarketingConsent":false,
                 "promoCode":"%s"}
                """.formatted(shop.slug(), UUID.randomUUID(), shop.productId(), phone, expected, promoCode);
        return sendWithKey("POST", "/orders", body, UUID.randomUUID(), "10.9.0." + (int) (Math.random() * 250 + 1));
    }

    /** Lance les appels en même temps, derrière un même signal de départ. */
    private List<HttpResponse<String>> inParallel(int count, Call call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        try {
            CountDownLatch ready = new CountDownLatch(count);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<HttpResponse<String>>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = i;
                Callable<HttpResponse<String>> task = () -> {
                    ready.countDown();
                    go.await();
                    return call.run(index);
                };
                futures.add(pool.submit(task));
            }
            ready.await();
            go.countDown();
            List<HttpResponse<String>> responses = new ArrayList<>();
            for (var future : futures) {
                responses.add(future.get());
            }
            return responses;
        } finally {
            pool.shutdownNow();
        }
    }

    private interface Call {
        HttpResponse<String> run(int index) throws Exception;
    }

    /** Aucun champ hors du contrat, et tous ceux qu'il exige. */
    private void assertEventFollowsContract(JsonNode data) throws Exception {
        Path file = Path.of("..", "..", "..", "contracts", "events", "commerce.order.created.v1.json");
        JsonNode schema = json.readTree(Files.readString(file));
        for (JsonNode required : schema.get("required")) {
            assertThat(data.has(required.asString()))
                    .as("champ obligatoire " + required.asString())
                    .isTrue();
        }
        Map<String, JsonNode> properties = new TreeMap<>();
        schema.get("properties").properties().forEach(entry -> properties.put(entry.getKey(), entry.getValue()));
        for (String field : data.propertyNames()) {
            assertThat(properties).as("propriété " + field).containsKey(field);
        }
    }

    private HttpResponse<String> send(String method, String path, String body, String token, String ifMatch, String ip)
            throws Exception {
        return send(method, path, body, token, ifMatch, null, ip);
    }

    private HttpResponse<String> sendWithKey(String method, String path, String body, UUID idempotencyKey, String ip)
            throws Exception {
        return send(method, path, body, null, null, idempotencyKey, ip);
    }

    private HttpResponse<String> send(
            String method, String path, String body, String token, String ifMatch, UUID idempotencyKey, String ip)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (ifMatch != null) {
            request.header("If-Match", ifMatch);
        }
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey.toString());
        }
        if (ip != null) {
            request.header("X-Client-Ip", ip);
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
