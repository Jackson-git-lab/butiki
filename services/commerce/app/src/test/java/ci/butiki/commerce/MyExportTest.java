package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.privacy.SubjectLookup;
import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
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
 * Part de Commerce dans l'export des données d'une personne : commandes et fiches de toutes les boutiques, boutiques
 * possédées, et rien de ce qui appartient à quelqu'un d'autre.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class MyExportTest {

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

    @MockitoBean
    SubjectLookup subjects;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private record Shop(String slug, UUID id, String productId, UUID ownerAccount) {}

    private Shop publishedShop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "donnees-" + UUID.randomUUID().toString().substring(0, 8);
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
        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner);
        send("PUT", "/shops/" + shopId + "/delivery/options", """
                {"pickup":true,"cashOnDelivery":true,"freeShippingFromAmount":10000}
                """, owner);
        send("POST", "/shops/" + shopId + "/delivery/zones", """
                {"name":"Abidjan nord","areas":["Cocody"],"feeAmount":1500,"delay":"2 h"}
                """, owner);
        TestSubscriptions.activate(jdbc, shopId);
        send("POST", "/shops/" + shopId + "/publish", null, owner);
        return new Shop(slug, shopId, productId, account);
    }

    private static String newPhone() {
        return "+22507" + ThreadLocalRandom.current().nextLong(10_000_000L, 99_999_999L);
    }

    private UUID order(Shop shop, String phone, String name, UUID account) throws Exception {
        String body = """
                {"shopSlug":"%s","cartId":"%s",
                 "lines":[{"productId":"%s","variantId":null,"quantity":2,"seenPriceAmount":5000}],
                 "customer":{"name":"%s","phone":"%s"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":"portail bleu"},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":10000,"smsMarketingConsent":false}
                """.formatted(shop.slug(), UUID.randomUUID(), shop.productId(), name, phone);
        var response = send("POST", "/orders", body, account == null ? null : tokens.customer(account));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(json.readTree(response.body()).get("id").asString());
    }

    /** Une commande d'avant les fiches clients : ni rattachement, ni fiche. */
    private void predateCustomerFiles(Shop shop, UUID orderId) {
        ShopContext.run(
                shop.id(),
                () -> transactions.executeWithoutResult(tx -> {
                    UUID file = jdbc.queryForObject(
                            "select shop_customer_id from orders.orders where id = ?", UUID.class, orderId);
                    jdbc.update("update orders.orders set shop_customer_id = null where id = ?", orderId);
                    jdbc.update("delete from orders.shop_customers where id = ?", file);
                }));
    }

    private JsonNode export(UUID account, String verifiedPhone, String verifiedEmail, List<UUID> owned)
            throws Exception {
        when(subjects.current(anyString()))
                .thenReturn(new SubjectLookup.Subject(account, verifiedPhone, verifiedEmail, owned));
        var response = send("GET", "/orders/mine/export", null, tokens.customer(account));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
        return json.readTree(response.body());
    }

    private static boolean absent(JsonNode node, String field) {
        return node.path(field).isNull() || node.path(field).isMissingNode();
    }

    @Test
    void aVerifiedPhoneBringsItsCustomerFileAndItsOrdersInEveryShop() throws Exception {
        Shop first = publishedShop();
        Shop second = publishedShop();
        String phone = newPhone();
        order(first, phone, "Awa", null);
        order(second, phone, "Awa", null);
        order(first, newPhone(), "Moussa", null);

        JsonNode body = export(UUID.randomUUID(), phone, null, List.of());

        assertThat(body.get("customerFiles")).hasSize(2);
        assertThat(body.get("orders")).hasSize(2);
        assertThat(body.get("orders").get(0).get("detailsOmitted").asBoolean()).isFalse();
        assertThat(body.toString()).doesNotContain("Moussa");
    }

    @Test
    void theShopsThatBlockedTheVerifiedNumberAreListed() throws Exception {
        Shop shop = publishedShop();
        String phone = newPhone();
        var blocked = send(
                "POST",
                "/shops/" + shop.id() + "/blocked-phones",
                "{\"phone\":\"" + phone + "\"}",
                tokens.owner(shop.ownerAccount(), shop.id()));
        assertThat(blocked.statusCode()).as(blocked.body()).isEqualTo(201);

        JsonNode body = export(UUID.randomUUID(), phone, null, List.of());

        assertThat(body.get("blockedPhones")).hasSize(1);
        assertThat(body.get("blockedPhones").get(0).get("phone").asString()).isEqualTo(phone);
        assertThat(export(UUID.randomUUID(), null, null, List.of()).get("blockedPhones"))
                .isEmpty();
    }

    @Test
    void anotherAccountGetsNothingAndAnUnverifiedNumberIsIgnored() throws Exception {
        Shop shop = publishedShop();
        String phone = newPhone();
        UUID buyer = UUID.randomUUID();
        order(shop, phone, "Awa", buyer);

        // Identité ne donne pas un numéro non vérifié.
        JsonNode stranger = export(UUID.randomUUID(), null, null, List.of());

        assertThat(stranger.get("orders")).isEmpty();
        assertThat(stranger.get("customerFiles")).isEmpty();
        assertThat(stranger.get("ownedShops")).isEmpty();

        // Le compte lié à la fiche garde sa commande, pas la fiche : le numéro saisi ne prouve rien.
        JsonNode own = export(buyer, null, null, List.of());
        assertThat(own.get("orders")).hasSize(1);
        assertThat(own.get("orders")
                        .get(0)
                        .get("order")
                        .get("customer")
                        .get("name")
                        .asString())
                .isEqualTo("Awa");
        assertThat(own.get("customerFiles")).isEmpty();
    }

    @Test
    void anOrderFoundByItsPhoneAloneComesWithoutNameOrAddress() throws Exception {
        Shop shop = publishedShop();
        String phone = newPhone();
        String otherPhone = newPhone();
        UUID guest = order(shop, phone, "Ancien Titulaire", null);
        predateCustomerFiles(shop, guest);
        UUID account = UUID.randomUUID();
        UUID own = order(shop, otherPhone, "Awa", account);
        predateCustomerFiles(shop, own);

        JsonNode body = export(account, phone, null, List.of());

        assertThat(body.get("customerFiles")).isEmpty();
        assertThat(body.get("orders")).hasSize(2);
        for (JsonNode entry : body.get("orders")) {
            JsonNode order = entry.get("order");
            if (order.get("id").asString().equals(guest.toString())) {
                assertThat(entry.get("detailsOmitted").asBoolean()).isTrue();
                assertThat(absent(order.get("customer"), "name")).isTrue();
                assertThat(absent(order.get("delivery"), "landmark")).isTrue();
                assertThat(absent(order.get("delivery"), "district")).isTrue();
                assertThat(order.get("totalAmount").asLong()).isEqualTo(10_000);
            } else {
                assertThat(order.get("id").asString()).isEqualTo(own.toString());
                assertThat(entry.get("detailsOmitted").asBoolean()).isFalse();
                assertThat(order.get("delivery").get("landmark").asString()).isEqualTo("portail bleu");
            }
        }
        assertThat(body.toString()).doesNotContain("Ancien Titulaire");
    }

    @Test
    void theOwnedShopsComeWithTheirSubscriptionAndOnlyToTheirOwner() throws Exception {
        Shop mine = publishedShop();
        Shop other = publishedShop();

        JsonNode body = export(mine.ownerAccount(), null, null, List.of(mine.id(), other.id()));

        assertThat(body.get("ownedShops")).hasSize(1);
        JsonNode shop = body.get("ownedShops").get(0);
        assertThat(shop.get("profile").get("slug").asString()).isEqualTo(mine.slug());
        assertThat(shop.get("profile").get("legal").get("sellerName").asString())
                .isEqualTo("Awa Koné");
        assertThat(shop.get("subscription").get("status").asString()).isEqualTo("ACTIVE");
    }

    @Test
    void anOldAuthenticationOrARefusalOfIdentityStopsTheExport() throws Exception {
        UUID account = UUID.randomUUID();
        var old = send(
                "GET",
                "/orders/mine/export",
                null,
                tokens.platform(account, "CUSTOMER", false, Instant.now().minus(Duration.ofMinutes(11))));
        assertThat(old.statusCode()).isEqualTo(403);
        assertThat(old.body()).contains("auth.reauthentication-required");
        assertThat(send("GET", "/orders/mine/export", null, null).statusCode()).isEqualTo(401);

        when(subjects.current(anyString()))
                .thenThrow(new SubjectLookup.RefusedException(429, "privacy.export-limit", 3600L));
        var limited = send("GET", "/orders/mine/export", null, tokens.customer(account));
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.body()).contains("privacy.export-limit");
        assertThat(limited.headers().firstValue("Retry-After")).hasValue("3600");
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .header("X-Client-Ip", "10.8.0." + ThreadLocalRandom.current().nextInt(1, 250));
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
