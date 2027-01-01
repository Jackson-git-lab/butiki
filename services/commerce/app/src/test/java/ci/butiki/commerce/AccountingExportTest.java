package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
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

/** L'export comptable sur PostgreSQL réel : contenu des fichiers, isolation des boutiques et accès. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class AccountingExportTest {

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

    /** La boutique d'Abidjan : ses jours sont ceux d'UTC. */
    private final LocalDate today = LocalDate.now(ZoneOffset.UTC);

    private String period() {
        return "?from=" + today.minusDays(1) + "&to=" + today;
    }

    private HttpResponse<String> export(Shop shop, String file, String query) throws Exception {
        return send("GET", "/shops/" + shop.id() + "/exports/" + file + query, null, shop.owner());
    }

    private void business(Shop shop) {
        jdbc.update("update subscriptions.subscriptions set plan_code = 'BUSINESS' where shop_id = ?", shop.id());
    }

    private void deliver(Shop shop, UUID order) throws Exception {
        status(shop, order, "PREPARING");
        status(shop, order, "SHIPPED");
        status(shop, order, "DELIVERED");
    }

    @Test
    void exportsSalesAndRefundsOfTheShopOnly() throws Exception {
        Shop shop = publishedShop();
        business(shop);
        UUID wax = product(shop, "Pagne wax", 50, 0);
        JsonNode sold = placeOrder(shop, wax);
        UUID soldId = UUID.fromString(sold.get("id").asString());
        deliver(shop, soldId);
        JsonNode unpaid = placeOrder(shop, wax);
        var refunded = send(
                "POST",
                "/shops/" + shop.id() + "/orders/" + soldId + "/refund",
                "{\"mode\":\"DECLARED_BY_MERCHANT\",\"amount\":11500,\"declaredOn\":\"" + today + "\"}",
                shop.owner());
        assertThat(refunded.statusCode()).as(refunded.body()).isEqualTo(200);

        Shop other = publishedShop();
        business(other);

        var response = export(shop, "sales.csv", period());

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElseThrow()).startsWith("text/csv");
        assertThat(response.headers().firstValue("Content-Disposition").orElseThrow())
                .contains("ventes-" + today.minusDays(1) + "_" + today + ".csv");
        String[] lines = response.body().split("\r\n");
        assertThat(lines).hasSize(3);
        String number = sold.get("number").asString();
        assertThat(lines[1]).endsWith(";Vente;" + number + ";À la livraison;10000;0;1500;11500;0;11500;;;;XOF");
        assertThat(lines[2])
                .endsWith(";Remboursement;" + number + ";À la livraison;;;;;;;;;Déclaré par le commerçant;XOF");
        assertThat(response.body()).doesNotContain(unpaid.get("number").asString(), "Awa", "0712345678");
        assertThat(export(other, "sales.csv", period()).body().split("\r\n")).hasSize(1);
    }

    @Test
    void exportsOneLinePerInvoiceLine() throws Exception {
        Shop shop = publishedShop();
        business(shop);
        invoice(shop);

        var response = export(shop, "invoices.csv", period() + "&lang=en");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        String[] lines = response.body().split("\r\n");
        assertThat(lines).hasSize(3);
        assertThat(lines[1]).contains(",BTK-TEST-", ",Abonnement Business,40000,XOF");
        assertThat(lines[2]).endsWith(",Frais du prestataire de paiement,800,XOF");
    }

    @Test
    void asksForTheRightPlanARecentSignInAndABoundedPeriod() throws Exception {
        Shop shop = publishedShop();
        var refused = export(shop, "sales.csv", period());
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).contains("\"code\":\"plan.feature-unavailable\"");

        business(shop);
        String stale = tokens.owner(UUID.randomUUID(), shop.id(), Instant.now().minus(1, ChronoUnit.HOURS));
        for (String file : new String[] {"sales.csv", "invoices.csv"}) {
            var old = send("GET", "/shops/" + shop.id() + "/exports/" + file + period(), null, stale);
            assertThat(old.statusCode()).isEqualTo(403);
            assertThat(old.body()).contains("\"code\":\"auth.reauthentication-required\"");

            var tooLong = export(shop, file, "?from=" + today.minusDays(366) + "&to=" + today);
            assertThat(tooLong.statusCode()).isEqualTo(400);
            assertThat(tooLong.body()).contains("\"code\":\"export.invalid-period\"");
        }
    }

    /** Une facture d'abonnement avec ses frais, posée directement avec son échéance. */
    private void invoice(Shop shop) {
        UUID charge = UUID.randomUUID();
        ShopContext.run(
                shop.id(),
                () -> new TransactionTemplate(transactionManager).execute(tx -> {
                    jdbc.update("""
                    insert into subscriptions.charges
                        (shop_id, id, plan_code, period_start, period_end, kind, merchant_amount, fee_amount,
                         gross_amount, currency, status, paid_at)
                    values (?, ?, 'BUSINESS', now(), now() + interval '30 days', 'RENEWAL', 40000, 800, 40800, 'XOF',
                            'PAID', now())
                    """, shop.id(), charge);
                    return jdbc.update("""
                    insert into subscriptions.invoices
                        (shop_id, id, number, charge_id, issued_at, period_start, period_end, seller, buyer, lines,
                         total_amount, currency)
                    values (?, ?, ?, ?, now(), now(), now() + interval '30 days', '{}', '{}',
                            '[{"label":"Abonnement Business","amount":40000},
                              {"label":"Frais du prestataire de paiement","amount":800}]', 40800, 'XOF')
                    """, shop.id(), UUID.randomUUID(), "BTK-TEST-" + charge, charge);
                }));
    }

    private Shop publishedShop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "export-" + UUID.randomUUID().toString().substring(0, 8);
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
    private JsonNode placeOrder(Shop shop, UUID product) throws Exception {
        String body = """
                {"shopSlug":"%s","cartId":"%s",
                 "lines":[{"productId":"%s","variantId":null,"quantity":2,"seenPriceAmount":5000}],
                 "customer":{"name":"Awa K.","phone":"0712345678"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":null},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":11500,"smsMarketingConsent":false}
                """.formatted(shop.slug(), UUID.randomUUID(), product);
        var response = send("POST", "/orders", body, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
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
