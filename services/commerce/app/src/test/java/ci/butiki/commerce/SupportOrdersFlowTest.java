package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopRepository;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Vue support par HTTP : recherche entre boutiques, téléphone masqué et journal des accès. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class SupportOrdersFlowTest {

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    ShopRepository shops;

    @Test
    void aPhoneSearchCrossesShopsMasksTheNumberAndIsLogged() throws Exception {
        String phone = "+2250712" + ThreadLocalRandom.current().nextInt(100_000, 999_999);
        UUID first = shop();
        UUID second = shop();
        UUID order = order(first, phone);
        order(second, phone);
        order(second, "+2250700000001");
        UUID agent = UUID.randomUUID();
        String support = tokens.platform(agent, "SUPPORT", true, Instant.now());

        var found = call("POST", "/admin/orders/search", "{\"phone\":\"" + phone + "\"}", support);

        assertThat(found.statusCode()).isEqualTo(200);
        assertThat(found.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(found.body()).doesNotContain(phone);
        var items = json.readTree(found.body()).get("items");
        assertThat(items.size()).isEqualTo(2);
        assertThat(items.get(0).get("maskedPhone").asString())
                .isEqualTo("+225 •••• " + phone.substring(phone.length() - 2));

        var detail = call("GET", "/admin/orders/" + first + "/" + order, null, support);
        assertThat(detail.statusCode()).isEqualTo(200);
        assertThat(detail.body()).doesNotContain(phone);
        assertThat(call("GET", "/admin/orders/" + second + "/" + order, null, support)
                        .statusCode())
                .isEqualTo(404);
        assertThat(call("POST", "/admin/orders/search", "{\"phone\":\"0712\"}", support)
                        .statusCode())
                .isEqualTo(400);

        var log = transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            return jdbc.queryForList(
                    "select action, search_fingerprint from orders.support_access_log"
                            + " where actor_account_id = ? order by created_at",
                    agent);
        });
        assertThat(log).extracting(row -> row.get("action")).containsExactly("SEARCH", "VIEW");
        assertThat(String.valueOf(log.getFirst().get("search_fingerprint"))).doesNotContain(phone);
    }

    private UUID shop() {
        UUID shopId = UUID.randomUUID();
        TestShops.create(shops, shopId, Country.CI);
        return shopId;
    }

    private UUID order(UUID shopId, String phone) {
        UUID id = UUID.randomUUID();
        ShopContext.run(
                shopId,
                () -> transactions.executeWithoutResult(tx -> jdbc.update(
                        "insert into orders.orders (shop_id, id, number, status, payment_method, customer_phone,"
                                + " subtotal_amount, total_amount, payable_amount, currency)"
                                + " values (?, ?, ?, 'PENDING_PAYMENT', 'CASH_ON_DELIVERY', ?, 100, 100, 100, 'XOF')",
                        shopId,
                        id,
                        Integer.toString(ThreadLocalRandom.current().nextInt(1001, 999_999)),
                        phone)));
        return id;
    }

    private HttpResponse<String> call(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
