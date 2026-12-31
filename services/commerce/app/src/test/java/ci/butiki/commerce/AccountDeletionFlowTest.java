package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.privacy.ErasureSubjects;
import ci.butiki.commerce.privacy.SubjectLookup;
import ci.butiki.commerce.shop.ShopOwners;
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
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Suppression d'un compte avec PostgreSQL et RabbitMQ réels : une commande en cours fait attendre, puis l'identité est
 * effacée et les montants restent ; la redemander ne change rien.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class AccountDeletionFlowTest {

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

    @Autowired
    RabbitTemplate rabbit;

    @MockitoBean
    ShopOwners owners;

    @MockitoBean
    ErasureSubjects subjects;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private record Shop(String slug, UUID id, String productId, String owner) {}

    @Test
    void waitsForTheOrderThenErasesTheBuyerInEveryShop() throws Exception {
        Shop shop = publishedShop();
        UUID account = UUID.randomUUID();
        String phone = "+22507" + ThreadLocalRandom.current().nextLong(10_000_000L, 99_999_999L);
        UUID ofAccount = order(shop, "+2250500000001", account);
        UUID ofPhone = order(shop, phone, null);
        UUID ofSomeoneElse = order(shop, "+2250500000002", null);
        when(subjects.find(any())).thenReturn(Optional.of(new SubjectLookup.Subject(account, phone, null, List.of())));
        UUID request = UUID.randomUUID();

        ask(request, account);
        awaitReply(request, "WAITING");
        assertThat(column(shop, "customer_name", ofPhone)).isEqualTo("Awa K.");

        for (UUID order : List.of(ofAccount, ofPhone)) {
            assertThat(send(
                                    "POST",
                                    "/shops/" + shop.id() + "/orders/" + order + "/status",
                                    "{\"status\":\"CANCELLED\"}",
                                    shop.owner())
                            .statusCode())
                    .isEqualTo(200);
        }
        ask(request, account);
        awaitReply(request, "DONE");

        for (UUID order : List.of(ofAccount, ofPhone)) {
            assertThat(column(shop, "customer_name", order)).isNull();
            assertThat(column(shop, "customer_account_id", order)).isNull();
            assertThat(column(shop, "customer_phone", order)).isEqualTo("+99900000000");
            assertThat(((Number) column(shop, "total_amount", order)).longValue())
                    .isEqualTo(11_500);
        }
        // La commande d'une autre personne n'est pas touchée.
        assertThat(column(shop, "customer_name", ofSomeoneElse)).isEqualTo("Awa K.");

        ask(request, account);
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(replies(request, "DONE")).isEqualTo(2));
    }

    private void ask(UUID request, UUID account) {
        String body = """
                {"id":"%s","type":"identity.account.erasure-requested","version":1,"occurredAt":"%s",\
                "shopId":"00000000-0000-0000-0000-000000000000","correlationId":"c-1",\
                "data":{"requestId":"%s","accountId":"%s"}}\
                """.formatted(UUID.randomUUID(), Instant.now(), request, account);
        rabbit.send(
                "butiki.identity",
                "identity.account.erasure-requested",
                new Message(body.getBytes(StandardCharsets.UTF_8)));
    }

    private void awaitReply(UUID request, String outcome) {
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(replies(request, outcome)).isPositive());
    }

    private int replies(UUID request, String outcome) {
        return jdbc.queryForObject(
                "select count(*) from shop.outbox_events where type = 'commerce.account.erasure-processed'"
                        + " and payload ->> 'requestId' = ? and payload ->> 'outcome' = ?",
                Integer.class,
                request.toString(),
                outcome);
    }

    private Object column(Shop shop, String column, UUID order) {
        Map<String, Object> row = ShopContext.run(
                shop.id(),
                () -> transactions.execute(
                        tx -> jdbc.queryForMap("select " + column + " from orders.orders where id = ?", order)));
        return row.get(column);
    }

    private Shop publishedShop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "depart-" + UUID.randomUUID().toString().substring(0, 8);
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
        // Sans les informations légales, la boutique ne se publie pas.
        send("PUT", "/shops/" + shopId + "/legal", LEGAL, owner);
        send("PUT", "/shops/" + shopId + "/delivery/options", """
                {"pickup":true,"cashOnDelivery":true,"freeShippingFromAmount":null}
                """, owner);
        send("POST", "/shops/" + shopId + "/delivery/zones", """
                {"name":"Abidjan nord","areas":["Cocody"],"feeAmount":1500,"delay":"2 h"}
                """, owner);
        TestSubscriptions.activate(jdbc, shopId);
        var published = send("POST", "/shops/" + shopId + "/publish", null, owner);
        assertThat(published.statusCode()).as(published.body()).isEqualTo(200);
        return new Shop(slug, shopId, productId, owner);
    }

    private UUID order(Shop shop, String phone, UUID account) throws Exception {
        String body = """
                {"shopSlug":"%s","cartId":"%s",
                 "lines":[{"productId":"%s","variantId":null,"quantity":2,"seenPriceAmount":5000}],
                 "customer":{"name":"Awa K.","phone":"%s"},
                 "delivery":{"method":"HOME","area":"Cocody","district":"Riviera 2","landmark":null},
                 "paymentMethod":"CASH_ON_DELIVERY","expectedPayableAmount":11500,"smsMarketingConsent":false}
                """.formatted(shop.slug(), UUID.randomUUID(), shop.productId(), phone);
        var response = send("POST", "/orders", body, account == null ? null : tokens.customer(account));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(json.readTree(response.body()).get("id").asString());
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
