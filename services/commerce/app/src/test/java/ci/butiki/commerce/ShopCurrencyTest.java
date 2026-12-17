package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.commerce.orders.Customer;
import ci.butiki.commerce.orders.NewOrder;
import ci.butiki.commerce.orders.OrderLine;
import ci.butiki.commerce.orders.Orders;
import ci.butiki.commerce.orders.PaymentMethod;
import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** La devise vient du pays de la boutique, du produit à la commande, et la base refuse les autres. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class ShopCurrencyTest {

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

    @Autowired
    Orders orders;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @ParameterizedTest
    @EnumSource(
            value = Country.class,
            names = {"CI", "GN", "GM"})
    void productCartAndOrderUseTheCurrencyOfTheShop(Country country) throws Exception {
        String currency = country.currency().getCurrencyCode();
        UUID account = UUID.randomUUID();
        String slug = "devise-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account), null);
        UUID shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        moveTo(shopId, country);
        String owner = tokens.owner(account, shopId);

        // La devise envoyée par le navigateur est ignorée.
        JsonNode product = json.readTree(
                send("POST", "/shops/" + shopId + "/products", """
                        {"name":"Pagne wax","priceAmount":5000,"currency":"EUR","status":"ACTIVE",
                         "stockQuantity":50}
                        """, owner, null).body());
        assertThat(product.get("currency").asString()).isEqualTo(currency);
        String productId = product.get("id").asString();

        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner, null);
        send("PUT", "/shops/" + shopId + "/delivery/options", """
                {"pickup":true,"cashOnDelivery":true,"freeShippingFromAmount":null}
                """, owner, null);
        TestSubscriptions.activate(jdbc, shopId);
        send("POST", "/shops/" + shopId + "/publish", null, owner, null);

        UUID cartId = UUID.randomUUID();
        String cartPath = "/public/shops/" + slug + "/carts/" + cartId;
        JsonNode empty = json.readTree(send("GET", cartPath, null, null, null).body());
        assertThat(empty.get("currency").asString()).isEqualTo(currency);

        var placed = send("POST", "/orders", """
                {"shopSlug":"%s","cartId":"%s",
                 "lines":[{"productId":"%s","variantId":null,"quantity":2,"seenPriceAmount":5000}],
                 "customer":{"name":"Awa K.","phone":"07 12 34 56 78"},
                 "delivery":{"method":"PICKUP"},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":10000,"smsMarketingConsent":false}
                """.formatted(slug, cartId, productId), null, UUID.randomUUID());
        assertThat(placed.statusCode()).as(placed.body()).isEqualTo(201);
        JsonNode order = json.readTree(placed.body());
        assertThat(order.get("currency").asString()).isEqualTo(currency);
        assertThat(order.get("totalAmount").asLong()).isEqualTo(10_000);
    }

    @Test
    void theDatabaseRefusesACurrencyNoCountryUses() {
        var order = new NewOrder(
                "1001",
                PaymentMethod.CASH_ON_DELIVERY,
                new Customer(null, "+2250700000001", "Awa"),
                List.of(new OrderLine(UUID.randomUUID(), null, "Pagne wax", null, 1, 5_000)),
                0,
                Currency.getInstance("EUR"));

        assertThatThrownBy(() -> ShopContext.run(UUID.randomUUID(), () -> orders.place(order)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_orders_currency");
    }

    @Test
    void aTokenForAShopThatDoesNotExistGetsNotFound() throws Exception {
        UUID unknown = UUID.randomUUID();

        var refused = send(
                "POST",
                "/shops/" + unknown + "/products",
                "{\"name\":\"Pagne wax\",\"priceAmount\":5000}",
                tokens.owner(UUID.randomUUID(), unknown),
                null);

        assertThat(refused.statusCode()).isEqualTo(404);
        assertThat(refused.body()).contains("\"code\":\"shop.not-found\"");
    }

    /** Les autres pays ne sont pas encore ouverts à l'inscription : le pays est changé en base. */
    private void moveTo(UUID shopId, Country country) {
        var tx = new TransactionTemplate(transactionManager);
        int updated = ShopContext.run(
                shopId,
                () -> tx.execute(status ->
                        jdbc.update("update shop.shops set country = ? where id = ?", country.code(), shopId)));
        assertThat(updated).isEqualTo(1);
    }

    private HttpResponse<String> send(String method, String path, String body, String token, UUID key)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        if (key != null) {
            request.header("Idempotency-Key", key.toString());
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
