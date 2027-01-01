package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.shop.ShopRepository;
import ci.butiki.commerce.shop.ShopSlug;
import ci.butiki.commerce.shop.ShopSlugRepository;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Badge du vendeur par RabbitMQ et HTTP, avec PostgreSQL réel : nom couvert, décisions de l'équipe. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class ShopVerificationTest {

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    RabbitTemplate rabbit;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ShopRepository shops;

    @Autowired
    ShopSlugRepository slugs;

    @Autowired
    PlatformTransactionManager transactionManager;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void theBadgeFollowsJekoTheSellerNameAndTheTeam() throws Exception {
        UUID shopId = UUID.randomUUID();
        TestShops.create(shops, shopId, Country.CI);
        String owner = tokens.owner(UUID.randomUUID(), shopId);
        String admin = tokens.platform(UUID.randomUUID(), "ADMIN", true, Instant.now());
        legal(shopId, owner, "Awa Koné");
        String slug = ShopContext.run(
                shopId, () -> shops.findById(shopId).orElseThrow().getSlug());
        // La vitrine cherche la boutique dans l'annuaire des adresses, que TestShops ne remplit pas.
        slugs.save(new ShopSlug(slug, shopId));
        assertThat(badge(slug)).isFalse();

        publish(shopId, "READY", Instant.now());
        await(() -> verification(shopId, owner).get("identityVerified").asBoolean());
        assertThat(badge(slug)).isTrue();

        legal(shopId, owner, "Fatou Traoré");
        assertThat(badge(slug)).isFalse();
        assertThat(verification(shopId, owner).get("state").asString()).isEqualTo("NAME_TO_REVIEW");
        var waiting = send("GET", "/admin/shops/verifications?status=NAME_TO_REVIEW&limit=100", null, admin);
        assertThat(waiting.body()).contains(shopId.toString(), "Fatou Traoré");

        assertThat(decide(shopId, admin, "CONFIRM_NAME", "Awa Koné").statusCode())
                .isEqualTo(409);
        assertThat(decide(shopId, admin, "CONFIRM_NAME", "Fatou Traoré").statusCode())
                .isEqualTo(200);
        assertThat(badge(slug)).isTrue();

        assertThat(decide(shopId, admin, "WITHDRAW", null).statusCode()).isEqualTo(200);
        assertThat(badge(slug)).isFalse();

        publish(shopId, "SUSPENDED", Instant.now().plusSeconds(1));
        publish(shopId, "NONE", Instant.now().plusSeconds(2));
        await(() -> "WITHDRAWN".equals(verification(shopId, owner).get("state").asString()) && log(shopId) >= 5);
    }

    @Test
    void aNameEnteredAfterTheVerificationGetsNoBadge() throws Exception {
        UUID shopId = UUID.randomUUID();
        TestShops.create(shops, shopId, Country.CI);
        String owner = tokens.owner(UUID.randomUUID(), shopId);
        publish(shopId, "READY", Instant.now());
        await(() -> "VERIFIED".equals(verification(shopId, owner).get("state").asString()));

        legal(shopId, owner, "Awa Koné");

        assertThat(verification(shopId, owner).get("state").asString()).isEqualTo("NAME_TO_REVIEW");
        assertThat(verification(shopId, owner).get("identityVerified").asBoolean())
                .isFalse();
    }

    private int log(UUID shopId) {
        return ShopContext.run(
                shopId,
                () -> new TransactionTemplate(transactionManager)
                        .execute(tx -> jdbc.queryForObject(
                                "select count(*) from shop.identity_verification_log where shop_id = ?",
                                Integer.class,
                                shopId)));
    }

    private void legal(UUID shopId, String token, String sellerName) throws Exception {
        String body = """
                {"sellerName":"%s","address":"Cocody, Abidjan","email":"awa@example.com",
                 "phone":"+2250712345678","taxesIncluded":true}""".formatted(sellerName);
        assertThat(send("PUT", "/shops/" + shopId + "/legal", body, token).statusCode())
                .isEqualTo(200);
    }

    private boolean badge(String slug) throws Exception {
        var response = send("GET", "/public/shops/" + slug, null, null);
        assertThat(response.statusCode()).isEqualTo(200);
        return json.readTree(response.body()).get("identityVerified").asBoolean();
    }

    private JsonNode verification(UUID shopId, String token) {
        try {
            return json.readTree(send("GET", "/shops/" + shopId + "/verification", null, token)
                    .body());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private HttpResponse<String> decide(UUID shopId, String token, String decision, String sellerName)
            throws Exception {
        String name = sellerName == null ? "null" : "\"" + sellerName + "\"";
        String body = """
                {"decision":"%s","reason":"Examen de l'équipe","sellerName":%s}""".formatted(decision, name);
        return send("POST", "/admin/shops/" + shopId + "/verification/decision", body, token);
    }

    private HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void publish(UUID shopId, String status, Instant occurredAt) {
        String envelope = """
                {"id":"%s","type":"payments.account.changed","version":1,"occurredAt":"%s","shopId":"%s",
                 "correlationId":"test","data":{"status":"%s"}}""".formatted(UUID.randomUUID(), occurredAt, shopId, status);
        rabbit.send(
                "butiki.payments",
                "payments.account.changed",
                new Message(envelope.getBytes(StandardCharsets.UTF_8), new MessageProperties()));
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(20));
        while (!condition.getAsBoolean()) {
            assertThat(Instant.now()).isBefore(deadline);
            Thread.sleep(100);
        }
    }
}
