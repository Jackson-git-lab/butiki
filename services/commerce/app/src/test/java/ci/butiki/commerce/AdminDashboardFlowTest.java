package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopRepository;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Tableau de bord et journal de l'équipe par HTTP : montants par devise, tous les journaux, et la suite des pages. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class AdminDashboardFlowTest {

    // Loin dans le futur : la base est partagée, ces lignes restent en tête du journal.
    private static final Instant BASE = Instant.parse("2090-01-01T00:00:00Z");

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

    @Autowired
    StringRedisTemplate redis;

    @Test
    void theOverviewKeepsEachCurrencyApart() throws Exception {
        String support = tokens.platform(UUID.randomUUID(), "SUPPORT", true, Instant.now());
        JsonNode before = overview(support);
        UUID shop = shop();
        order(shop, "DELIVERED", "XOF", 1_000);
        order(shop, "DELIVERED", "GNF", 50_000);
        order(shop, "CANCELLED", "GNF", 70_000);

        JsonNode after = overview(support);

        assertThat(figure(after, "XOF", "volume") - figure(before, "XOF", "volume"))
                .isEqualTo(1_000);
        assertThat(figure(after, "GNF", "volume") - figure(before, "GNF", "volume"))
                .isEqualTo(50_000);
        assertThat(figure(after, "GNF", "orders") - figure(before, "GNF", "orders"))
                .isEqualTo(2);
        assertThat(figure(after, "GNF", "paidOrders") - figure(before, "GNF", "paidOrders"))
                .isEqualTo(1);
        assertThat(drafts(after) - drafts(before)).isEqualTo(1);
    }

    @Test
    void theJournalGathersEveryModuleAndContinuesWhereItStopped() throws Exception {
        UUID shop = shop();
        UUID actor = UUID.randomUUID();
        writeEveryJournal(shop, actor);
        String admin = tokens.platform(UUID.randomUUID(), "ADMIN", true, Instant.now());

        List<String> sources = new ArrayList<>();
        String query = "?limit=2";
        // Sept lignes, deux par page : la dernière est sur la quatrième.
        for (int page = 0; page < 4; page++) {
            JsonNode body = read("/admin/audit" + query, admin);
            if (page < 3) {
                assertThat(body.get("hasMore").asBoolean()).isTrue();
            }
            for (JsonNode entry : body.get("items")) {
                if (actor.toString().equals(entry.path("actor").asString())) {
                    sources.add(entry.get("source").asString());
                }
            }
            JsonNode last = body.get("items").get(body.get("items").size() - 1);
            query = "?limit=2&before=" + last.get("at").asString() + "&beforeId="
                    + last.get("id").asString();
        }

        assertThat(sources)
                .containsExactly(
                        "SUBSCRIPTION",
                        "PLAN",
                        "SUPPORT_ACCESS",
                        "PRODUCT_MODERATION",
                        "VERIFICATION",
                        "SHOP_CLOSURE",
                        "SHOP_MODERATION");
    }

    @Test
    void theSupportDoesNotReadTheJournal() throws Exception {
        String support = tokens.platform(UUID.randomUUID(), "SUPPORT", true, Instant.now());

        assertThat(call("/admin/audit", support).statusCode()).isEqualTo(403);
    }

    /** Une ligne par journal, à une seconde d'écart, de la modération (la plus ancienne) à la période manuelle. */
    private void writeEveryJournal(UUID shop, UUID actor) {
        ShopContext.run(
                shop,
                () -> transactions.executeWithoutResult(tx -> {
                    jdbc.update(
                            "insert into shop.moderation_log (id, shop_id, action, previous_status, new_status, reason,"
                                    + " actor_account_id, created_at)"
                                    + " values (?, ?, 'SUSPEND', 'ACTIVE', 'SUSPENDED', 'Motif', ?, ?)",
                            UUID.randomUUID(),
                            shop,
                            actor,
                            at(1));
                    jdbc.update(
                            "insert into shop.closure_log (id, shop_id, action, reason, actor_account_id, created_at)"
                                    + " values (?, ?, 'REOPENED', 'Motif', ?, ?)",
                            UUID.randomUUID(),
                            shop,
                            actor,
                            at(2));
                    jdbc.update(
                            "insert into shop.identity_verification_log (id, shop_id, action, new_status, reason,"
                                    + " actor_account_id, created_at)"
                                    + " values (?, ?, 'BADGE_WITHDRAWN', 'READY', 'Motif', ?, ?)",
                            UUID.randomUUID(),
                            shop,
                            actor,
                            at(3));
                    jdbc.update(
                            "insert into catalog.product_moderation_log (shop_id, id, action, reason, actor_account_id,"
                                    + " created_at) values (?, ?, 'DISMISS', 'Motif', ?, ?)",
                            shop,
                            UUID.randomUUID(),
                            actor,
                            at(4));
                    jdbc.update(
                            "insert into orders.support_access_log (id, actor_account_id, action, search_fingerprint,"
                                    + " created_at) values (?, ?, 'SEARCH', 'empreinte', ?)",
                            UUID.randomUUID(),
                            actor,
                            at(5));
                    jdbc.update(
                            "insert into subscriptions.plan_changes (id, plan_code, action, after, reason,"
                                    + " actor_account_id, created_at)"
                                    + " values (?, 'ESSENTIEL', 'ACTIVATED', '{}'::jsonb, 'Motif', ?, ?)",
                            UUID.randomUUID(),
                            actor,
                            at(6));
                    jdbc.update(
                            "insert into subscriptions.subscriptions (shop_id, owner_account_id, country, plan_code,"
                                    + " status, trial_granted) values (?, ?, 'CI', 'ESSENTIEL', 'TRIAL_ENDED', false)",
                            shop,
                            UUID.randomUUID());
                    jdbc.update(
                            "insert into subscriptions.subscription_events (shop_id, type, to_status, detail, actor, at)"
                                    + " values (?, 'PAID', 'ACTIVE', '{\"method\":\"MANUAL\"}'::jsonb, ?, ?)",
                            shop,
                            actor.toString(),
                            at(7));
                }));
    }

    private static Timestamp at(int seconds) {
        return Timestamp.from(BASE.plusSeconds(seconds));
    }

    private JsonNode overview(String token) throws Exception {
        redis.delete("commerce:admin:overview");
        return read("/admin/overview", token);
    }

    private static long figure(JsonNode overview, String currency, String field) {
        for (JsonNode line : overview.get("orders")) {
            if (line.get("currency").asString().equals(currency)) {
                return line.get(field).asLong();
            }
        }
        return 0;
    }

    private static long drafts(JsonNode overview) {
        for (JsonNode line : overview.get("shops")) {
            if (line.get("country").asString().equals("CI")
                    && line.get("status").asString().equals("DRAFT")) {
                return line.get("count").asLong();
            }
        }
        return 0;
    }

    private UUID shop() {
        UUID shopId = UUID.randomUUID();
        TestShops.create(shops, shopId, Country.CI);
        return shopId;
    }

    private void order(UUID shopId, String status, String currency, long amount) {
        ShopContext.run(
                shopId,
                () -> transactions.executeWithoutResult(tx -> jdbc.update(
                        "insert into orders.orders (shop_id, id, number, status, payment_method, customer_phone,"
                                + " subtotal_amount, total_amount, payable_amount, currency)"
                                + " values (?, ?, ?, ?, 'CASH_ON_DELIVERY', '+2250700000002', ?, ?, ?, ?)",
                        shopId,
                        UUID.randomUUID(),
                        Integer.toString(ThreadLocalRandom.current().nextInt(1001, 999_999)),
                        status,
                        amount,
                        amount,
                        amount,
                        currency)));
    }

    private JsonNode read(String path, String token) throws Exception {
        var response = call(path, token);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
        return json.readTree(response.body());
    }

    private HttpResponse<String> call(String path, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token)
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
