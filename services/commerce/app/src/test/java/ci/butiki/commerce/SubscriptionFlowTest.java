package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Essai, offres, publication, activation hors ligne et pause, par HTTP avec PostgreSQL réel. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
@TestPropertySource(properties = "butiki.subscriptions.scheduler.interval=300ms")
class SubscriptionFlowTest {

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

    private record Shop(UUID id, String slug, String owner) {}

    private Shop createShop(UUID account) throws Exception {
        String slug = "abo-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account));
        assertThat(created.statusCode()).isEqualTo(201);
        UUID id = UUID.fromString(json.readTree(created.body()).get("id").asString());
        return new Shop(id, slug, tokens.owner(account, id));
    }

    @Test
    void aNewShopStartsItsTrialAndShowsThePriceWithFees() throws Exception {
        Shop shop = createShop(UUID.randomUUID());

        JsonNode subscription = json.readTree(send("GET", "/shops/" + shop.id() + "/subscription", null, shop.owner())
                .body());

        assertThat(subscription.get("status").asString()).isEqualTo("TRIALING");
        assertThat(subscription.get("planCode").asString()).isEqualTo("ESSENTIEL");
        assertThat(subscription.get("publishable").asBoolean()).isFalse();
        assertThat(subscription.get("paymentAvailable").asBoolean()).isTrue();
        assertThat(subscription.get("trialEndsAt").isNull()).isFalse();
        assertThat(subscription.get("pricing").get("amount").asLong()).isEqualTo(5000);
        assertThat(subscription.get("pricing").get("feeAmount").asLong()).isEqualTo(153);
        assertThat(subscription.get("pricing").get("grossAmount").asLong()).isEqualTo(5153);
        assertThat(subscription.get("quotas").get("products").get("max").asInt())
                .isEqualTo(200);
    }

    @Test
    void theSecondShopOfAnOwnerStartsWithoutTrial() throws Exception {
        UUID account = UUID.randomUUID();
        Shop first = createShop(account);
        Shop second = createShop(account);

        assertThat(status(first)).isEqualTo("TRIALING");
        assertThat(status(second)).isEqualTo("TRIAL_ENDED");
    }

    @Test
    void anotherShopCannotReadTheSubscription() throws Exception {
        Shop shop = createShop(UUID.randomUUID());
        String otherOwner = tokens.owner(UUID.randomUUID(), UUID.randomUUID());

        assertThat(send("GET", "/shops/" + shop.id() + "/subscription", null, otherOwner)
                        .statusCode())
                .isEqualTo(403);
    }

    @Test
    void publicPlansListThePricesOfTheCountry() throws Exception {
        JsonNode ci = json.readTree(
                send("GET", "/public/plans?country=CI", null, null).body());
        assertThat(ci.get(0).get("code").asString()).isEqualTo("ESSENTIEL");
        assertThat(ci.get(0).get("available").asBoolean()).isTrue();
        assertThat(ci.get(0).get("currency").asString()).isEqualTo("XOF");
        assertThat(ci.get(0).get("amount").asLong()).isEqualTo(5000);
        assertThat(ci.get(0).get("grossAmount").asLong()).isEqualTo(5153);

        JsonNode uganda = json.readTree(
                send("GET", "/public/plans?country=UG", null, null).body());
        assertThat(uganda.get(0).get("available").asBoolean())
                .as("pas de prix en UGX")
                .isFalse();
        assertThat(uganda.get(0).get("amount").isNull()).isTrue();

        var unknown = send("GET", "/public/plans?country=XX", null, null);
        assertThat(unknown.statusCode()).isEqualTo(400);
        assertThat(unknown.body()).contains("\"code\":\"plans.country-invalid\"");
    }

    @Test
    void anOfflinePeriodOpensTheShopAndAnOverduePeriodPausesIt() throws Exception {
        Shop shop = createShop(UUID.randomUUID());
        send("PUT", "/shops/" + shop.id() + "/legal", LEGAL, shop.owner());
        String admin = tokens.platform(UUID.randomUUID(), "ADMIN", true, Instant.now());
        String body = "{\"amount\":5000,\"note\":\"Virement du 17 décembre\"}";
        String path = "/admin/shops/" + shop.id() + "/subscription/manual-period";
        assertThat(send("POST", path, body, tokens.platform(UUID.randomUUID(), "ADMIN", false, Instant.now()))
                        .statusCode())
                .as("sans validation en deux étapes")
                .isEqualTo(403);
        var stale = send(
                "POST",
                path,
                body,
                tokens.platform(UUID.randomUUID(), "ADMIN", true, Instant.now().minusSeconds(660)));
        assertThat(stale.statusCode()).isEqualTo(403);
        assertThat(stale.body()).contains("\"code\":\"auth.reauthentication-required\"");

        assertThat(send("POST", "/admin/shops/" + shop.id() + "/subscription/manual-period", body, shop.owner())
                        .statusCode())
                .as("réservé à l'équipe")
                .isEqualTo(403);
        var activated = send("POST", "/admin/shops/" + shop.id() + "/subscription/manual-period", body, admin);
        assertThat(activated.statusCode()).isEqualTo(200);
        assertThat(json.readTree(activated.body()).get("status").asString()).isEqualTo("ACTIVE");
        assertThat(send("POST", "/shops/" + shop.id() + "/publish", null, shop.owner())
                        .statusCode())
                .isEqualTo(200);
        assertThat(send("GET", "/public/shops/" + shop.slug() + "/products", null, null)
                        .statusCode())
                .isEqualTo(200);

        // Échéance passée depuis plus longtemps que la grâce : la tâche planifiée rattrape les deux pas.
        jdbc.update("""
                update subscriptions.subscriptions
                set current_period_end = now() - interval '9 days', next_action_at = now() - interval '9 days'
                where shop_id = ?
                """, shop.id());
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(status(shop)).isEqualTo("PAUSED"));

        JsonNode pausedShop = json.readTree(
                send("GET", "/public/shops/" + shop.slug(), null, null).body());
        assertThat(pausedShop.get("paused").asBoolean()).isTrue();
        assertThat(pausedShop.get("published").asBoolean()).isFalse();
        assertThat(send("GET", "/public/shops/" + shop.slug() + "/products", null, null)
                        .statusCode())
                .as("ni catalogue ni panier en pause")
                .isEqualTo(404);
        assertThat(send("POST", "/shops/" + shop.id() + "/publish", null, shop.owner())
                        .statusCode())
                .isEqualTo(409);

        send("POST", "/admin/shops/" + shop.id() + "/subscription/manual-period", body, admin);
        assertThat(status(shop)).isEqualTo("ACTIVE");
        assertThat(send("GET", "/public/shops/" + shop.slug() + "/products", null, null)
                        .statusCode())
                .as("un paiement remet la boutique en ligne")
                .isEqualTo(200);
        assertThat(events(shop)).containsExactly("TRIAL_STARTED", "PAID", "PAST_DUE", "PAUSED", "PAID");
    }

    /** Le journal est sous Row-Level Security : on le lit dans le contexte de la boutique. */
    private List<String> events(Shop shop) {
        return ShopContext.run(
                shop.id(),
                () -> new TransactionTemplate(transactionManager)
                        .execute(status -> jdbc.queryForList(
                                "select type from subscriptions.subscription_events where shop_id = ? order by position",
                                String.class,
                                shop.id())));
    }

    private String status(Shop shop) throws Exception {
        return json.readTree(send("GET", "/shops/" + shop.id() + "/subscription", null, shop.owner())
                        .body())
                .get("status")
                .asString();
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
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
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
