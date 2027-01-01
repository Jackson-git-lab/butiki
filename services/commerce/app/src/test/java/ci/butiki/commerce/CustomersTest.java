package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Clients de la boutique par HTTP avec PostgreSQL et Valkey réels : fiche créée et rapprochée à la commande sans
 * doublon, recherche, consentement, annulation, isolation entre boutiques, export et effacement.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class CustomersTest {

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

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    /** Une boutique en ligne : produit à 5 000 (stock 500), Cocody à 1 500, livraison offerte dès 10 000 d'articles. */
    private record Shop(String slug, UUID id, String productId, String owner) {
        String customers() {
            return "/shops/" + id + "/customers";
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

    /** Commande de deux pagnes (10 000, livraison offerte) à Cocody, payée à la livraison. */
    private JsonNode order(Shop shop, String phone, String name, boolean smsConsent) throws Exception {
        return order(shop, phone, name, smsConsent, null);
    }

    /** Idem, avec la version du libellé de consentement que la vitrine envoie ; null : le champ est omis. */
    private JsonNode order(Shop shop, String phone, String name, boolean smsConsent, String consentVersion)
            throws Exception {
        String version = consentVersion == null ? "" : ",\"smsConsentVersion\":\"" + consentVersion + "\"";
        var response = placeOrder(shop, phone, name, smsConsent, version);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return json.readTree(response.body());
    }

    private java.net.http.HttpResponse<String> placeOrder(
            Shop shop, String phone, String name, boolean smsConsent, String extra) throws Exception {
        String body = """
                {"shopSlug":"%s","cartId":"%s",
                 "lines":[{"productId":"%s","variantId":null,"quantity":2,"seenPriceAmount":5000}],
                 "customer":{"name":"%s","phone":"%s"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":"portail bleu"},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":10000,"smsMarketingConsent":%s%s}
                """.formatted(shop.slug(), UUID.randomUUID(), shop.productId(), name, phone, smsConsent, extra);
        return send(
                "POST", "/orders", body, null, null, UUID.randomUUID(), "10.9.0." + (int) (Math.random() * 250 + 1));
    }

    private JsonNode list(Shop shop, String query) throws Exception {
        var response = send("GET", shop.customers() + query, null, shop.owner(), null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private JsonNode fiche(Shop shop, String customerId) throws Exception {
        var response = send("GET", shop.customers() + "/" + customerId, null, shop.owner(), null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private String onlyCustomerId(Shop shop) throws Exception {
        JsonNode customers = list(shop, "");
        assertThat(customers.get("items")).hasSize(1);
        return customers.get("items").get(0).get("id").asString();
    }

    @Test
    void theCustomerIsCreatedOnceAndMatchedByPhoneWhateverTheFormat() throws Exception {
        Shop shop = publishedShop();

        order(shop, "07 00 00 00 01", "Awa K.", false);
        order(shop, "+2250700000001", "Awa Koné", false);
        order(shop, "+2250700000002", "Moussa", false);

        JsonNode customers = list(shop, "");
        assertThat(customers.get("totalItems").asInt()).isEqualTo(2);
        JsonNode awa = null;
        for (JsonNode item : customers.get("items")) {
            if ("+2250700000001".equals(item.get("phone").asString())) {
                awa = item;
            }
        }
        assertThat(awa).isNotNull();
        // Le nom du premier achat est gardé : le rapprochement complète, il n'écrase pas.
        assertThat(awa.get("name").asString()).isEqualTo("Awa K.");
        assertThat(awa.get("ordersCount").asInt()).isEqualTo(2);
        assertThat(awa.get("totalSpentAmount").asLong()).isEqualTo(20_000);
        assertThat(awa.get("currency").asString()).isEqualTo("XOF");
        assertThat(awa.get("smsMarketingConsent").asBoolean()).isFalse();

        JsonNode detail = fiche(shop, awa.get("id").asString());
        assertThat(detail.get("orders")).hasSize(2);
        assertThat(detail.get("orders").get(0).get("customerPhone").asString()).isEqualTo("+2250700000001");
        // La même adresse commandée deux fois n'est retenue qu'une fois.
        assertThat(detail.get("addresses")).hasSize(1);
        assertThat(detail.get("addresses").get(0).get("district").asString()).isEqualTo("Riviera 2");
        assertThat(detail.get("addresses").get(0).get("landmark").asString()).isEqualTo("portail bleu");
        assertThat(detail.get("addresses").get(0).get("useCount").asInt()).isEqualTo(2);
    }

    @Test
    void theListIsSearchableByNameAndByPhoneAsTyped() throws Exception {
        Shop shop = publishedShop();
        order(shop, "+2250700000001", "Awa Koné", false);
        order(shop, "+2250712345678", "Moussa Traoré", false);

        assertThat(list(shop, "?q=traor").get("items")).hasSize(1);
        assertThat(list(shop, "?q=AWA").get("items")).hasSize(1);
        assertThat(list(shop, "?q=07%2012%2034").get("items")).hasSize(1);
        assertThat(list(shop, "?q=%25").get("items")).as("« % » est littéral").isEmpty();
        assertThat(list(shop, "?q=inconnu").get("totalItems").asInt()).isZero();
        assertThat(list(shop, "?size=1").get("totalPages").asInt()).isEqualTo(2);
    }

    @Test
    void marketingConsentIsGivenAtCheckoutAndOnlyTheMerchantRevokesIt() throws Exception {
        Shop shop = publishedShop();
        order(shop, "+2250700000001", "Awa", true);
        String id = onlyCustomerId(shop);
        assertThat(fiche(shop, id).get("customer").get("smsMarketingConsent").asBoolean())
                .isTrue();
        // Une commande sans case cochée ne retire pas le consentement déjà donné.
        order(shop, "+2250700000001", "Awa", false);
        assertThat(fiche(shop, id).get("customer").get("smsMarketingConsent").asBoolean())
                .isTrue();
        String revoke = shop.customers() + "/" + id + "/marketing-consent/revoke";

        var grant = send("POST", revoke, "{\"sms\":true}", shop.owner(), null);
        assertThat(grant.statusCode()).isEqualTo(400);
        assertThat(json.readTree(grant.body()).get("code").asString()).isEqualTo("customer.invalid");

        var revoked = send("POST", revoke, "{\"sms\":false}", shop.owner(), null);
        assertThat(revoked.statusCode()).as(revoked.body()).isEqualTo(200);
        JsonNode customer = json.readTree(revoked.body());
        assertThat(customer.get("smsMarketingConsent").asBoolean()).isFalse();
        assertThat(customer.get("smsConsentChangedAt").asString()).isNotBlank();
    }

    @Test
    void theConsentIsKeptWithItsProofAndTheCheckboxIsNeverRequired() throws Exception {
        Shop shop = publishedShop();

        // Case décochée : la commande passe, aucune preuve n'est gardée, même si une version est envoyée.
        order(shop, "+2250700000001", "Awa", false, "2026-12");
        String id = onlyCustomerId(shop);
        JsonNode before = fiche(shop, id).get("customer");
        assertThat(before.get("smsMarketingConsent").asBoolean()).isFalse();
        assertThat(before.has("smsConsentVersion")).isFalse();
        assertThat(before.has("smsConsentChangedAt")).isFalse();

        order(shop, "+2250700000001", "Awa", true, "2026-12");
        JsonNode given = fiche(shop, id).get("customer");
        assertThat(given.get("smsMarketingConsent").asBoolean()).isTrue();
        assertThat(given.get("smsConsentVersion").asString()).isEqualTo("2026-12");
        assertThat(given.get("smsConsentChangedAt").asString()).isNotBlank();

        // Un libellé libre n'est pas une version : la commande est refusée.
        var invalid = placeOrder(shop, "+2250700000002", "Moussa", true, ",\"smsConsentVersion\":\"<b>x</b>\"");
        assertThat(invalid.statusCode()).isEqualTo(400);

        var revoked = send(
                "POST",
                shop.customers() + "/" + id + "/marketing-consent/revoke",
                "{\"sms\":false}",
                shop.owner(),
                null);
        assertThat(revoked.statusCode()).as(revoked.body()).isEqualTo(200);
        assertThat(json.readTree(revoked.body()).has("smsConsentVersion")).isFalse();
    }

    @Test
    void cancellingAnOrderTakesItOutOfTheCounters() throws Exception {
        Shop shop = publishedShop();
        JsonNode first = order(shop, "+2250700000001", "Awa", false);
        order(shop, "+2250700000001", "Awa", false);
        String id = onlyCustomerId(shop);

        var cancelled = send(
                "POST",
                "/shops/" + shop.id() + "/orders/" + first.get("id").asString() + "/status",
                "{\"status\":\"CANCELLED\"}",
                shop.owner(),
                null);
        assertThat(cancelled.statusCode()).as(cancelled.body()).isEqualTo(200);

        JsonNode customer = fiche(shop, id).get("customer");
        assertThat(customer.get("ordersCount").asInt()).isEqualTo(1);
        assertThat(customer.get("totalSpentAmount").asLong()).isEqualTo(10_000);
    }

    @Test
    void theMerchantCorrectsTheCustomerAndEmailsStayUnique() throws Exception {
        Shop shop = publishedShop();
        order(shop, "+2250700000001", "Awa", false);
        order(shop, "+2250700000002", "Moussa", false);
        JsonNode items = list(shop, "").get("items");
        String awa = items.get(1).get("id").asString();
        String moussa = items.get(0).get("id").asString();

        var updated = send(
                "PUT",
                shop.customers() + "/" + awa,
                "{\"name\":\"Awa Koné\",\"email\":\" Awa@Example.com \"}",
                shop.owner(),
                null);
        assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
        assertThat(json.readTree(updated.body()).get("email").asString()).isEqualTo("awa@example.com");

        var taken = send(
                "PUT",
                shop.customers() + "/" + moussa,
                "{\"name\":\"Moussa\",\"email\":\"awa@example.com\"}",
                shop.owner(),
                null);
        assertThat(taken.statusCode()).isEqualTo(409);
        assertThat(json.readTree(taken.body()).get("code").asString()).isEqualTo("customer.email-taken");

        var invalid = send("PUT", shop.customers() + "/" + moussa, "{\"email\":\"oops\"}", shop.owner(), null);
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(json.readTree(invalid.body()).get("fields").get(0).asString())
                .isEqualTo("email");
    }

    @Test
    void aShopNeverSeesTheCustomersOfAnotherShop() throws Exception {
        Shop shopA = publishedShop();
        Shop shopB = publishedShop();
        order(shopA, "+2250700000001", "Awa", true);
        order(shopB, "+2250700000001", "Awa", false);
        String idA = onlyCustomerId(shopA);

        // Le même numéro est deux clients distincts, un par boutique.
        String idB = onlyCustomerId(shopB);
        assertThat(idB).isNotEqualTo(idA);
        assertThat(fiche(shopB, idB).get("customer").get("smsMarketingConsent").asBoolean())
                .isFalse();

        for (String path : List.of("", "/export", "/erasure")) {
            String method = "/erasure".equals(path) ? "POST" : "GET";
            var response = send(method, shopB.customers() + "/" + idA + path, null, shopB.owner(), null);
            assertThat(response.statusCode())
                    .as("%s %s".formatted(method, path))
                    .isEqualTo(404);
            assertThat(json.readTree(response.body()).get("code").asString()).isEqualTo("customer.not-found");
        }
        var rename = send("PUT", shopB.customers() + "/" + idA, "{\"name\":\"Intrus\"}", shopB.owner(), null);
        assertThat(rename.statusCode()).as(rename.body()).isEqualTo(404);
        var revoke = send(
                "POST",
                shopB.customers() + "/" + idA + "/marketing-consent/revoke",
                "{\"sms\":false}",
                shopB.owner(),
                null);
        assertThat(revoke.statusCode()).as(revoke.body()).isEqualTo(404);
        assertThat(fiche(shopA, idA).get("customer").get("smsMarketingConsent").asBoolean())
                .isTrue();
        // Le jeton d'une boutique n'ouvre pas la liste de l'autre.
        assertThat(send("GET", shopA.customers(), null, shopB.owner(), null).statusCode())
                .isEqualTo(403);
        assertThat(send("GET", shopA.customers(), null, null, null).statusCode())
                .isEqualTo(401);
        // La fiche d'A est intacte, et la base elle-même cache A à B.
        assertThat(fiche(shopA, idA).get("customer").get("ordersCount").asInt()).isEqualTo(1);
        Integer visibleToB = asShop(
                shopB,
                () -> transactions.execute(status -> jdbc.queryForObject(
                        "select count(*) from orders.shop_customers where id = ?::uuid", Integer.class, idA)));
        assertThat(visibleToB).isZero();
    }

    @Test
    void aBlockedNumberCannotOrderInThatShopUntilItIsUnblocked() throws Exception {
        Shop shop = publishedShop();
        Shop other = publishedShop();
        JsonNode first = order(shop, "+2250700000001", "Awa", false);
        String blocks = "/shops/" + shop.id() + "/blocked-phones";

        var blocked = send("POST", blocks, "{\"phone\":\"07 00 00 00 01\"}", shop.owner(), null);
        assertThat(blocked.statusCode()).as(blocked.body()).isEqualTo(201);
        assertThat(json.readTree(blocked.body()).get("phone").asString()).isEqualTo("+2250700000001");
        String blockId = json.readTree(blocked.body()).get("id").asString();
        assertThat(send("POST", blocks, "{\"phone\":\"+2250700000001\"}", shop.owner(), null)
                        .statusCode())
                .isEqualTo(200);
        assertThat(send("POST", blocks, "{\"phone\":\"abc\"}", shop.owner(), null)
                        .statusCode())
                .isEqualTo(400);

        var refused = placeOrder(shop, "+2250700000001", "Awa", false, "");
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(422);
        assertThat(json.readTree(refused.body()).get("code").asString()).isEqualTo("order.unavailable");
        assertThat(refused.body()).doesNotContainIgnoringCase("bloqu").doesNotContainIgnoringCase("block");
        order(other, "+2250700000001", "Awa", false);

        String detail = "/shops/" + shop.id() + "/orders/" + first.get("id").asString();
        assertThat(json.readTree(send("GET", detail, null, shop.owner(), null).body())
                        .get("blockedPhoneId")
                        .asString())
                .isEqualTo(blockId);
        // La liste d'une boutique ne montre rien à l'autre.
        assertThat(json.readTree(send("GET", "/shops/" + other.id() + "/blocked-phones", null, other.owner(), null)
                                .body())
                        .get("items"))
                .isEmpty();
        String export = send("GET", shop.customers() + "/" + onlyCustomerId(shop) + "/export", null, shop.owner(), null)
                .body();
        assertThat(json.readTree(export).has("phoneBlockedAt")).isTrue();

        assertThat(send("DELETE", blocks + "/" + blockId, null, shop.owner(), null)
                        .statusCode())
                .isEqualTo(204);
        order(shop, "+2250700000001", "Awa", false);
    }

    @Test
    void erasingACustomerRemovesTheBlockOfItsNumber() throws Exception {
        Shop shop = publishedShop();
        JsonNode placed = order(shop, "+2250700000001", "Awa", false);
        String blocks = "/shops/" + shop.id() + "/blocked-phones";
        send("POST", blocks, "{\"phone\":\"+2250700000001\"}", shop.owner(), null);
        String id = onlyCustomerId(shop);
        deliver(shop, placed);

        var erased = send("POST", shop.customers() + "/" + id + "/erasure", null, shop.owner(), null);

        assertThat(erased.statusCode()).as(erased.body()).isEqualTo(200);
        assertThat(json.readTree(send("GET", blocks, null, shop.owner(), null).body())
                        .get("items"))
                .isEmpty();
    }

    @Test
    void ordersPlacedBeforeCustomerFilesAreExportedAndErasedWithTheSamePhone() throws Exception {
        Shop shop = publishedShop();
        JsonNode old = order(shop, "+2250700000001", "Awa Koné", false);
        JsonNode other = order(shop, "+2250700000002", "Moussa", false);
        // Une commande d'avant les fiches clients n'est rattachée à aucune.
        asShop(
                shop,
                () -> transactions.execute(status -> jdbc.update(
                        "update orders.orders set shop_customer_id = null where id in (?::uuid, ?::uuid)",
                        old.get("id").asString(),
                        other.get("id").asString())));
        JsonNode recent = order(shop, "+2250700000001", "Awa Koné", false);
        String id = list(shop, "?q=0700000001").get("items").get(0).get("id").asString();

        var export = send("GET", shop.customers() + "/" + id + "/export", null, shop.owner(), null);
        assertThat(export.statusCode()).as(export.body()).isEqualTo(200);
        assertThat(json.readTree(export.body()).get("orders")).hasSize(2);
        assertThat(export.body()).doesNotContain("Moussa");

        deliver(shop, recent);
        String erasure = shop.customers() + "/" + id + "/erasure";
        assertThat(send("POST", erasure, null, shop.owner(), null).statusCode())
                .as("l'ancienne commande n'est pas terminée")
                .isEqualTo(409);
        deliver(shop, old);

        var erased = send("POST", erasure, null, shop.owner(), null);
        assertThat(erased.statusCode()).as(erased.body()).isEqualTo(200);
        assertThat(json.readTree(erased.body()).get("ordersKept").asInt()).isEqualTo(2);
        List<String> names = asShop(
                shop,
                () -> transactions.execute(status -> jdbc.queryForList(
                        "select coalesce(customer_name, '') from orders.orders order by 1", String.class)));
        assertThat(names).containsExactly("", "", "Moussa");
    }

    @Test
    void erasingRemovesTheIdentityEverywhereButKeepsTheAccountingOrders() throws Exception {
        Shop shop = publishedShop();
        JsonNode first = order(shop, "+2250700000001", "Awa Koné", true);
        JsonNode second = order(shop, "+2250700000001", "Awa Koné", false);
        String id = onlyCustomerId(shop);
        send(
                "PUT",
                shop.customers() + "/" + id,
                "{\"name\":\"Awa Koné\",\"email\":\"awa@example.com\"}",
                shop.owner(),
                null);
        String erasure = shop.customers() + "/" + id + "/erasure";

        var staff = send("POST", erasure, null, tokens.staff(UUID.randomUUID(), shop.id()), null);
        assertThat(staff.statusCode()).as("réservé au propriétaire").isEqualTo(403);
        assertThat(send(
                                "GET",
                                shop.customers() + "/" + id + "/export",
                                null,
                                tokens.staff(UUID.randomUUID(), shop.id()),
                                null)
                        .statusCode())
                .isEqualTo(403);

        var export = send("GET", shop.customers() + "/" + id + "/export", null, shop.owner(), null);
        assertThat(export.statusCode()).as(export.body()).isEqualTo(200);
        assertThat(export.headers().firstValue("Content-Disposition"))
                .hasValueSatisfying(h -> assertThat(h).contains("attachment"));
        JsonNode exported = json.readTree(export.body());
        assertThat(exported.get("customer").get("email").asString()).isEqualTo("awa@example.com");
        assertThat(exported.get("orders")).hasSize(2);
        assertThat(exported.get("orders").get(0).get("lines")).isNotEmpty();

        String stale = tokens.owner(UUID.randomUUID(), shop.id(), Instant.now().minus(Duration.ofMinutes(11)));
        for (var sensitive : List.of("GET /export", "POST /erasure")) {
            String[] call = sensitive.split(" ");
            var refused = send(call[0], shop.customers() + "/" + id + call[1], null, stale, null);
            assertThat(refused.statusCode()).as(sensitive).isEqualTo(403);
            assertThat(json.readTree(refused.body()).get("code").asString())
                    .isEqualTo("auth.reauthentication-required");
        }

        deliver(shop, first);
        var pending = send("POST", erasure, null, shop.owner(), null);
        assertThat(pending.statusCode()).as(pending.body()).isEqualTo(409);
        assertThat(json.readTree(pending.body()).get("code").asString()).isEqualTo("customer.orders-in-progress");
        assertThat(fiche(shop, id).get("customer").get("phone").asString()).isEqualTo("+2250700000001");
        String tracking = "/public/tracking/" + first.get("trackingToken").asString();
        assertThat(send("GET", tracking, null, null, null).statusCode()).isEqualTo(200);
        deliver(shop, second);

        var erased = send("POST", erasure, null, shop.owner(), null);
        assertThat(erased.statusCode()).as(erased.body()).isEqualTo(200);
        JsonNode result = json.readTree(erased.body());
        assertThat(result.get("ordersKept").asInt()).isEqualTo(2);
        assertThat(result.get("addressesDeleted").asInt()).isEqualTo(1);

        JsonNode detail = fiche(shop, id);
        JsonNode customer = detail.get("customer");
        assertThat(customer.get("erased").asBoolean()).isTrue();
        assertThat(customer.has("name")).isFalse();
        assertThat(customer.has("phone")).isFalse();
        assertThat(customer.has("email")).isFalse();
        assertThat(customer.get("smsMarketingConsent").asBoolean()).isFalse();
        assertThat(customer.get("totalSpentAmount").asLong())
                .as("la comptabilité reste")
                .isEqualTo(20_000);
        assertThat(detail.get("addresses")).isEmpty();
        assertThat(detail.get("orders")).hasSize(2);
        assertThat(detail.get("orders").get(0).get("totalAmount").asLong()).isEqualTo(10_000);
        assertThat(detail.get("orders").get(0).path("customerName").isNull()
                        || detail.get("orders").get(0).path("customerName").isMissingNode())
                .isTrue();
        assertThat(detail.get("orders").get(0).get("customerPhone").asString()).isEqualTo("+99900000000");
        assertThat(list(shop, "").get("items")).isEmpty();
        assertThat(list(shop, "?q=0700000001").get("items")).isEmpty();

        asShop(
                shop,
                () -> transactions.execute(status -> {
                    assertThat(jdbc.queryForList(
                                    "select delivery_landmark, customer_name, customer_account_id::text from orders.orders where shop_customer_id = ?::uuid",
                                    id))
                            .allSatisfy(row -> assertThat(row.values()).containsOnlyNulls());
                    Map<String, Object> log = jdbc.queryForMap("select * from orders.customer_erasures");
                    assertThat(log.keySet())
                            .containsExactlyInAnyOrder(
                                    "shop_id",
                                    "id",
                                    "shop_customer_id",
                                    "orders_kept",
                                    "addresses_deleted",
                                    "erased_at");
                    return null;
                }));

        assertThat(send("GET", tracking, null, null, null).statusCode())
                .as("le lien de suivi ne fonctionne plus")
                .isEqualTo(404);
        String payload = asShop(
                shop,
                () -> transactions.execute(status -> jdbc.queryForObject(
                        "select payload::text from orders.outbox_events where type = 'commerce.customer.erased'"
                                + " and shop_id = ?",
                        String.class,
                        shop.id())));
        JsonNode announced = json.readTree(payload);
        assertThat(announced.get("shopCustomerId").asString()).isEqualTo(id);
        assertThat(announced.get("orderIds")).hasSize(2);
        assertThat(announced.toString()).doesNotContain("0700000001").doesNotContain("Awa");

        // Redemander ne change rien ; et le même numéro qui recommande repart d'une fiche neuve.
        assertThat(json.readTree(send("POST", erasure, null, shop.owner(), null).body())
                        .get("ordersKept")
                        .asInt())
                .isEqualTo(2);
        order(shop, "+2250700000001", "Awa", false);
        JsonNode fresh = list(shop, "");
        assertThat(fresh.get("items")).hasSize(1);
        assertThat(fresh.get("items").get(0).get("id").asString()).isNotEqualTo(id);
        assertThat(fresh.get("items").get(0).get("ordersCount").asInt()).isEqualTo(1);
        assertThat(fresh.get("items").get(0).get("smsMarketingConsent").asBoolean())
                .isFalse();
    }

    @Test
    void theStopLinkWithdrawsTheConsentWithoutSigningIn() throws Exception {
        Shop shop = publishedShop();
        Shop other = publishedShop();
        String tracking = "/public/tracking/"
                + order(shop, "+2250700000001", "Awa", true)
                        .get("trackingToken")
                        .asString();
        String subscribers = "/shops/" + shop.id() + "/sms-subscribers";
        assertThat(json.readTree(send("GET", subscribers, null, shop.owner(), null)
                                .body())
                        .get("count")
                        .asInt())
                .isOne();
        assertThat(send("GET", subscribers, null, other.owner(), null).statusCode())
                .isEqualTo(403);

        String token = json.readTree(send("GET", tracking, null, null, null).body())
                .get("smsStopToken")
                .asString();
        assertThat(token).matches("[A-Za-z0-9_-]{34}");
        String link = "/public/shops/" + shop.slug() + "/sms-subscription/" + token;

        // La lecture ne désabonne pas.
        JsonNode read = json.readTree(send("GET", link, null, null, null).body());
        assertThat(read.get("subscribed").asBoolean()).isTrue();
        assertThat(read.get("shopName").asString()).isEqualTo("Chez Awa");

        // Jeton falsifié, ou présenté à une autre boutique.
        String forged = token.substring(0, 33) + (token.endsWith("A") ? "B" : "A");
        String base = "/public/shops/" + shop.slug() + "/sms-subscription/";
        assertThat(send("POST", base + forged + "/stop", null, null, null).statusCode())
                .isEqualTo(404);
        assertThat(send(
                                "POST",
                                "/public/shops/" + other.slug() + "/sms-subscription/" + token + "/stop",
                                null,
                                null,
                                null)
                        .statusCode())
                .isEqualTo(404);

        for (int i = 0; i < 2; i++) {
            var stopped = send("POST", link + "/stop", null, null, null);
            assertThat(stopped.statusCode()).as(stopped.body()).isEqualTo(200);
            assertThat(json.readTree(stopped.body()).get("subscribed").asBoolean())
                    .isFalse();
        }
        JsonNode customer = fiche(shop, onlyCustomerId(shop)).get("customer");
        assertThat(customer.get("smsMarketingConsent").asBoolean()).isFalse();
        assertThat(customer.has("smsConsentVersion")).isFalse();
        assertThat(json.readTree(send("GET", tracking, null, null, null).body()).has("smsStopToken"))
                .isFalse();
        assertThat(json.readTree(send("GET", subscribers, null, shop.owner(), null)
                                .body())
                        .get("count")
                        .asInt())
                .isZero();
    }

    /** Mène une commande payée à la livraison jusqu'à sa remise au client. */
    private void deliver(Shop shop, JsonNode order) throws Exception {
        for (String status : List.of("PREPARING", "SHIPPED", "DELIVERED")) {
            var response = send(
                    "POST",
                    shop.customers().replace("/customers", "/orders/")
                            + order.get("id").asString() + "/status",
                    "{\"status\":\"" + status + "\"}",
                    shop.owner(),
                    null);
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        }
    }

    /** Lecture sous la boutique : sans elle, la Row-Level Security ne laisse voir aucune ligne. */
    private <T> T asShop(Shop shop, Supplier<T> read) {
        return ShopContext.run(shop.id(), read);
    }

    private HttpResponse<String> send(String method, String path, String body, String token, String ifMatch)
            throws Exception {
        return send(method, path, body, token, ifMatch, null, null);
    }

    private HttpResponse<String> send(String method, String path, String body, String token, String ifMatch, String ip)
            throws Exception {
        return send(method, path, body, token, ifMatch, null, ip);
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
