package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Modération par l'administration, par HTTP avec PostgreSQL réel : droits, statuts, journal, vitrine, isolation. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class ShopModerationTest {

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
    ShopDirectory directory;

    @Autowired
    PlatformTransactionManager transactionManager;

    @MockitoBean
    ShopOwners owners;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private final UUID admin = UUID.randomUUID();
    private final UUID support = UUID.randomUUID();
    private UUID shopId;
    private String slug;
    private String adminToken;
    private String supportToken;
    private String ownerToken;

    @BeforeEach
    void createOnlineShop() throws Exception {
        UUID account = UUID.randomUUID();
        slug = "modere-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account));
        assertThat(created.statusCode()).isEqualTo(201);
        shopId = UUID.fromString(json.readTree(created.body()).get("id").asString());
        ownerToken = tokens.owner(account, shopId);
        assertThat(send("PUT", "/shops/" + shopId + "/legal", LEGAL, ownerToken).statusCode())
                .isEqualTo(200);
        TestSubscriptions.activate(jdbc, shopId);
        assertThat(send("POST", "/shops/" + shopId + "/publish", null, ownerToken)
                        .statusCode())
                .isEqualTo(200);
        adminToken = tokens.platform(admin, "ADMIN", true, Instant.now());
        supportToken = tokens.platform(support, "SUPPORT", true, Instant.now());
    }

    @Test
    void supportAndAdminReadTheShopsButOnlyAdminModerates() throws Exception {
        var list = send("GET", "/admin/shops?q=" + slug, null, supportToken);
        assertThat(list.statusCode()).isEqualTo(200);
        JsonNode page = json.readTree(list.body());
        assertThat(page.get("total").asInt()).isEqualTo(1);
        assertThat(page.get("items").get(0).get("moderation").asString()).isEqualTo("ACTIVE");
        // Ni informations légales ni contact dans la liste.
        assertThat(list.body()).doesNotContain("awa@example.com").doesNotContain("+2250712345678");

        assertThat(send("GET", "/admin/shops/" + shopId, null, supportToken).statusCode())
                .isEqualTo(200);
        var refused = send("POST", "/admin/shops/" + shopId + "/moderation", suspend("Fraude avérée"), supportToken);
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(moderationOf(shopId)).isEqualTo("ACTIVE");
    }

    @Test
    void anAdminNeedsTheSecondFactorAndARecentSignIn() throws Exception {
        String withoutMfa = tokens.platform(admin, "ADMIN", false, Instant.now());
        assertThat(send("POST", "/admin/shops/" + shopId + "/moderation", suspend("Fraude avérée"), withoutMfa)
                        .statusCode())
                .isEqualTo(403);

        String stale = tokens.platform(admin, "ADMIN", true, Instant.now().minus(30, ChronoUnit.MINUTES));
        var response = send("POST", "/admin/shops/" + shopId + "/moderation", suspend("Fraude avérée"), stale);
        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).contains("auth.reauthentication-required");
        assertThat(send("GET", "/admin/shops", null, withoutMfa).statusCode()).isEqualTo(403);
        assertThat(send("GET", "/admin/shops", null, ownerToken).statusCode()).isEqualTo(403);
        assertThat(moderationOf(shopId)).isEqualTo("ACTIVE");
    }

    @Test
    void aSuspendedShopIsHiddenAndNothingIsDeleted() throws Exception {
        assertThat(directory.publishedShopId(slug)).contains(shopId);
        assertThat(publicShop().get("published").asBoolean()).isTrue();

        var suspended =
                send("POST", "/admin/shops/" + shopId + "/moderation", suspend("Produits interdits"), adminToken);
        assertThat(suspended.statusCode()).isEqualTo(200);
        JsonNode detail = json.readTree(suspended.body());
        assertThat(detail.get("summary").get("moderation").asString()).isEqualTo("SUSPENDED");
        assertThat(detail.get("history").size()).isEqualTo(1);
        assertThat(detail.get("history").get(0).get("actorAccountId").asString())
                .isEqualTo(admin.toString());

        // Vitrine : indisponible, ni commande ni paiement (la boutique n'est plus « publiée » pour les autres modules).
        JsonNode view = publicShop();
        assertThat(view.get("published").asBoolean()).isFalse();
        assertThat(view.get("status").asString()).isEqualTo("SUSPENDED");
        assertThat(directory.publishedShopId(slug)).isEmpty();
        // Back-office du commerçant : le bandeau lit « moderation ».
        JsonNode mine =
                json.readTree(send("GET", "/shops/" + shopId, null, ownerToken).body());
        assertThat(mine.get("moderation").asString()).isEqualTo("SUSPENDED");
        // Rien n'est supprimé : le statut de publication, la boutique et son adresse restent.
        assertThat(mine.get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(jdbc.queryForObject("select count(*) from shop.shop_slugs where shop_id = ?", Integer.class, shopId))
                .isEqualTo(1);
        // Le commerçant ne rouvre pas lui-même une boutique suspendue.
        var republish = send("POST", "/shops/" + shopId + "/publish", null, ownerToken);
        assertThat(republish.statusCode()).isEqualTo(409);
        assertThat(republish.body()).contains("shop.not-publishable");
        assertThat(directory.publishedShopId(slug)).isEmpty();

        var reactivated = send(
                "POST", "/admin/shops/" + shopId + "/moderation", reactivate("Erreur de la plateforme"), adminToken);
        assertThat(reactivated.statusCode()).isEqualTo(200);
        assertThat(directory.publishedShopId(slug)).contains(shopId);
        assertThat(publicShop().get("published").asBoolean()).isTrue();
        assertThat(json.readTree(reactivated.body()).get("history").size()).isEqualTo(2);
    }

    @Test
    void aBannedShopStaysClosedAndTransitionsAreChecked() throws Exception {
        String url = "/admin/shops/" + shopId + "/moderation";
        assertThat(send("POST", url, reactivate("Rien à lever"), adminToken).statusCode())
                .isEqualTo(409);
        assertThat(send("POST", url, suspend("ok"), adminToken).statusCode()).isEqualTo(400);
        assertThat(send("POST", url, suspend(null), adminToken).statusCode()).isEqualTo(400);
        assertThat(send("POST", url, "{\"reason\":\"Fraude avérée\"}", adminToken)
                        .statusCode())
                .isEqualTo(400);

        assertThat(send("POST", url, ban("Fraude répétée"), adminToken).statusCode())
                .isEqualTo(200);
        var again = send("POST", url, suspend("Déjà bannie"), adminToken);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(again.body()).contains("shop.moderation-not-allowed");
        assertThat(directory.publishedShopId(slug)).isEmpty();
        assertThat(moderationOf(shopId)).isEqualTo("BANNED");
        assertThat(send(
                                "POST",
                                "/admin/shops/" + UUID.randomUUID() + "/moderation",
                                suspend("Inconnue ici"),
                                adminToken)
                        .statusCode())
                .isEqualTo(404);
    }

    @Test
    void theListFiltersAndPages() throws Exception {
        assertThat(send("POST", "/admin/shops/" + shopId + "/moderation", suspend("Signalements"), adminToken)
                        .statusCode())
                .isEqualTo(200);

        JsonNode suspended = json.readTree(
                send("GET", "/admin/shops?moderationStatus=SUSPENDED&country=CI&q=" + slug, null, supportToken)
                        .body());
        assertThat(suspended.get("items").size()).isEqualTo(1);
        JsonNode active =
                json.readTree(send("GET", "/admin/shops?moderationStatus=ACTIVE&q=" + slug, null, supportToken)
                        .body());
        assertThat(active.get("total").asInt()).isZero();
        // % et _ sont cherchés tels quels.
        JsonNode wildcard = json.readTree(
                send("GET", "/admin/shops?q=%25", null, supportToken).body());
        assertThat(wildcard.get("total").asInt()).isZero();
        JsonNode paged = json.readTree(
                send("GET", "/admin/shops?limit=1&offset=0", null, supportToken).body());
        assertThat(paged.get("items").size()).isEqualTo(1);
        assertThat(paged.get("total").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(send("GET", "/admin/shops?country=xx", null, supportToken).statusCode())
                .isEqualTo(400);
    }

    @Test
    void theLogIsAppendOnlyAndIsolatedPerShop() throws Exception {
        send("POST", "/admin/shops/" + shopId + "/moderation", suspend("Signalements"), adminToken);
        UUID other = UUID.randomUUID();
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        // Ajout seul : ni UPDATE ni DELETE, même dans la boutique concernée.
        Throwable update = catchThrowable(() -> inShop(
                tx,
                shopId,
                () -> jdbc.update("update shop.moderation_log set reason = 'x' where shop_id = ?", shopId)));
        assertThat(update).isInstanceOf(DataAccessException.class).hasMessageContaining("ajout seul");
        Throwable delete = catchThrowable(() ->
                inShop(tx, shopId, () -> jdbc.update("delete from shop.moderation_log where shop_id = ?", shopId)));
        assertThat(delete).isInstanceOf(DataAccessException.class).hasMessageContaining("ajout seul");

        // Row-Level Security : une autre boutique ne voit pas ce journal, sans boutique non plus.
        assertThat(inShop(tx, other, () -> count("select count(*) from shop.moderation_log where shop_id = ?", shopId)))
                .isZero();
        assertThat(inShop(
                        tx, shopId, () -> count("select count(*) from shop.moderation_log where shop_id = ?", shopId)))
                .isEqualTo(1);
        assertThat(count("select count(*) from shop.moderation_log where shop_id = ?", shopId))
                .isZero();
        // L'événement part dans l'outbox, sans motif ni nom.
        List<String> payloads = jdbc.queryForList(
                "select payload::text from shop.outbox_events where shop_id = ? and type = 'commerce.shop.moderated'",
                String.class,
                shopId);
        assertThat(payloads).hasSize(1);
        assertThat(payloads.getFirst())
                .contains("SUSPENDED")
                .doesNotContain("Signalements")
                .doesNotContain("Awa");
    }

    @Test
    void theAdministrationListIsReadOnly() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Throwable write = catchThrowable(() -> tx.executeWithoutResult(status -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            assertThat(count("select count(*) from shop.shops where id = ?", shopId))
                    .isEqualTo(1);
            jdbc.update("update shop.shops set moderation_status = 'BANNED' where id = ?", shopId);
            // 0 ligne modifiée : la politique de lecture ne donne aucun droit d'écriture.
            assertThat(count("select count(*) from shop.shops where id = ? and moderation_status = 'BANNED'", shopId))
                    .isZero();
        }));
        assertThat(write).isNull();
        assertThat(moderationOf(shopId)).isEqualTo("ACTIVE");
        // Sans la demande de lecture, aucune boutique n'est visible.
        assertThat(count("select count(*) from shop.shops where id = ?", shopId))
                .isZero();
    }

    private int count(String sql, Object arg) {
        return jdbc.queryForObject(sql, Integer.class, arg);
    }

    private <T> T inShop(TransactionTemplate tx, UUID id, java.util.function.Supplier<T> work) {
        return tx.execute(status -> {
            jdbc.queryForObject("select set_config('app.shop_id', ?, true)", String.class, id.toString());
            return work.get();
        });
    }

    private String moderationOf(UUID id) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        return inShop(
                tx,
                id,
                () -> jdbc.queryForObject("select moderation_status from shop.shops where id = ?", String.class, id));
    }

    private JsonNode publicShop() throws Exception {
        var response = send("GET", "/public/shops/" + slug, null, null);
        assertThat(response.statusCode()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private static String suspend(String reason) {
        return body("SUSPEND", reason);
    }

    private static String ban(String reason) {
        return body("BAN", reason);
    }

    private static String reactivate(String reason) {
        return body("REACTIVATE", reason);
    }

    private static String body(String action, String reason) {
        return reason == null
                ? "{\"action\":\"%s\"}".formatted(action)
                : "{\"action\":\"%s\",\"reason\":\"%s\"}".formatted(action, reason);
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
