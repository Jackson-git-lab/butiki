package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import ci.butiki.commerce.media.MediaStorage;
import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Fermeture d'une boutique par HTTP avec PostgreSQL et RabbitMQ réels : refus, factures, effacement, réouverture. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "butiki.privacy.closure-interval=1s")
@Import({TestcontainersConfiguration.class, TestTokens.class})
class ShopClosureTest {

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
    RabbitTemplate rabbit;

    @MockitoBean
    ShopOwners owners;

    // Pas de stockage objet dans ce test : la purge y trouve un dossier vide.
    @MockitoBean
    MediaStorage mediaStorage;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private record Shop(String slug, UUID id, String owner) {}

    @Test
    void anOrderInProgressRefusesTheClosureThenTheDataIsErasedAfterThirtyDaysAndInvoicesStay() throws Exception {
        Shop shop = publishedShop();
        UUID order = placeOrder(shop, product(shop));
        UUID invoice = invoice(shop);

        var refused = close(shop);
        assertThat(refused.statusCode()).as(refused.body()).isEqualTo(409);
        assertThat(refused.body()).contains("shop.orders-in-progress");

        assertThat(send(
                                "POST",
                                "/shops/" + shop.id() + "/orders/" + order + "/status",
                                "{\"status\":\"CANCELLED\"}",
                                shop.owner())
                        .statusCode())
                .isEqualTo(200);
        var closed = close(shop);
        assertThat(closed.statusCode()).as(closed.body()).isEqualTo(202);
        assertThat(send("GET", "/public/shops/" + shop.slug(), null, null).body())
                .doesNotContain("\"published\":true");

        inShop(shop.id(), () -> jdbc.update("""
                insert into shop.custom_domains (shop_id, id, host, is_primary, verification_token)
                values (?, ?, ?, true, 'jeton')
                """, shop.id(), UUID.randomUUID(), shop.slug() + ".example"));

        confirmPayments(shop);
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(
                                one(shop, "select payments_settled_at is not null from shop.shops where id = ?"))
                        .isEqualTo(Boolean.TRUE));
        // Avant 30 jours, plusieurs passages de la tâche n'effacent rien.
        Thread.sleep(2_500);
        assertThat(one(shop, "select legal is not null and purged_at is null from shop.shops where id = ?"))
                .isEqualTo(Boolean.TRUE);

        inShop(shop.id(), () -> jdbc.update("""
                update shop.shops set closed_at = now() - interval '31 days',
                    purge_notified_at = now() - interval '8 days' where id = ?
                """, shop.id()));
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(one(
                                shop, "select purged_at is not null and legal is null from shop.shops where id = ?"))
                        .isEqualTo(Boolean.TRUE));
        assertThat(one(shop, "select count(*) from shop.custom_domains where shop_id = ?"))
                .isEqualTo(0L);

        Map<String, Object> anonymised = inShop(
                shop.id(),
                () -> jdbc.queryForMap(
                        "select customer_name, customer_phone, total_amount from orders.orders where id = ?", order));
        assertThat(anonymised.get("customer_name")).isNull();
        assertThat(anonymised.get("customer_phone")).isNotEqualTo("+2250712345678");
        assertThat(((Number) anonymised.get("total_amount")).longValue()).isEqualTo(11_500);
        assertThat(one(shop, "select count(*) from orders.shop_customers where shop_id = ? and erased_at is null"))
                .isEqualTo(0L);
        assertThat(inShop(
                        shop.id(),
                        () -> jdbc.queryForObject(
                                "select buyer::text from subscriptions.invoices where id = ?", String.class, invoice)))
                .contains("Chez Awa");

        // Row-Level Security : sans boutique, le journal des fermetures est invisible.
        assertThat(jdbc.queryForObject(
                        "select count(*) from shop.closure_log where shop_id = ?", Long.class, shop.id()))
                .isZero();
        assertThat(inShop(
                        shop.id(),
                        () -> jdbc.queryForList(
                                "select action from shop.closure_log where shop_id = ? order by created_at",
                                String.class,
                                shop.id())))
                .isEqualTo(List.of("CLOSED", "PURGED"));
    }

    @Test
    void theTeamReopensAClosedShop() throws Exception {
        Shop shop = publishedShop();
        assertThat(close(shop).statusCode()).isEqualTo(202);
        String admin = tokens.platform(UUID.randomUUID(), "ADMIN", true, Instant.now());

        var reopened =
                send("POST", "/admin/shops/" + shop.id() + "/reopening", "{\"reason\":\"Fermée par erreur\"}", admin);

        assertThat(reopened.statusCode()).as(reopened.body()).isEqualTo(200);
        assertThat(one(shop, "select status from shop.shops where id = ?")).isEqualTo("DRAFT");
        assertThat(jdbc.queryForObject(
                        "select status from subscriptions.subscriptions where shop_id = ?", String.class, shop.id()))
                .isEqualTo("ACTIVE");
        assertThat(send("GET", "/shops/" + shop.id() + "/closure", null, shop.owner())
                        .statusCode())
                .isEqualTo(204);
    }

    private Shop publishedShop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "ferme-" + UUID.randomUUID().toString().substring(0, 8);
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

    private UUID product(Shop shop) throws Exception {
        var created = send(
                "POST",
                "/shops/" + shop.id() + "/products",
                "{\"name\":\"Pagne wax\",\"priceAmount\":5000,\"status\":\"ACTIVE\",\"stockQuantity\":10}",
                shop.owner());
        return UUID.fromString(json.readTree(created.body()).get("id").asString());
    }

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

    private UUID invoice(Shop shop) {
        UUID charge = Ids.next();
        UUID invoice = Ids.next();
        inShop(shop.id(), () -> jdbc.update("""
                insert into subscriptions.charges
                    (shop_id, id, plan_code, period_start, period_end, kind, merchant_amount, fee_amount, gross_amount,
                     currency, status, paid_at)
                values (?, ?, 'ESSENTIEL', now(), now() + interval '30 days', 'FIRST', 5000, 153, 5153, 'XOF', 'PAID', now())
                """, shop.id(), charge));
        inShop(shop.id(), () -> jdbc.update("""
                insert into subscriptions.invoices
                    (shop_id, id, number, charge_id, issued_at, period_start, period_end, seller, buyer, lines,
                     total_amount, currency)
                values (?, ?, ?, ?, now(), now(), now() + interval '30 days', '{}'::jsonb,
                        '{"name":"Chez Awa"}'::jsonb, '[]'::jsonb, 5153, 'XOF')
                """, shop.id(), invoice, "TEST-" + invoice, charge));
        return invoice;
    }

    private HttpResponse<String> close(Shop shop) throws Exception {
        return send("POST", "/shops/" + shop.id() + "/closure", "{\"name\":\"Chez Awa\"}", shop.owner());
    }

    private void confirmPayments(Shop shop) {
        String body = """
                {"id":"%s","type":"payments.account.closed","version":1,"occurredAt":"%s","shopId":"%s",\
                "correlationId":"c-1","data":{"closedAt":"%s"}}""".formatted(UUID.randomUUID(), Instant.now(), shop.id(), Instant.now());
        rabbit.send("butiki.payments", "payments.account.closed", new Message(body.getBytes(StandardCharsets.UTF_8)));
    }

    private Object one(Shop shop, String sql) {
        return inShop(shop.id(), () -> jdbc.queryForObject(sql, Object.class, shop.id()));
    }

    private <T> T inShop(UUID shopId, Supplier<T> work) {
        return ShopContext.run(shopId, () -> new TransactionTemplate(transactionManager).execute(status -> work.get()));
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (path.equals("/orders")) {
            request.header("Idempotency-Key", UUID.randomUUID().toString());
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
