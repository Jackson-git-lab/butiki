package ci.butiki.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.shop.ShopOwners;
import ci.butiki.commerce.subscriptions.InvoiceStorage;
import ci.butiki.commerce.tenancy.ShopContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Payer un abonnement : clic, échéance, demande à Paiements, paiement confirmé reçu de RabbitMQ, double paiement,
 * pause levée, ouverture du renouvellement à J-5 et lien public signé. PostgreSQL et RabbitMQ réels.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
@TestPropertySource(properties = "butiki.subscriptions.scheduler.interval=300ms")
class SubscriptionPaymentFlowTest {

    private static final String LEGAL = """
            {"sellerName":"Awa Koné","address":"Cocody Riviera 2, Abidjan","email":"awa@example.com",
             "phone":"+2250712345678","taxesIncluded":true}
            """;
    private static final String CHECKOUT = "{\"planCode\":\"ESSENTIEL\",\"expectedGrossAmount\":5153}";
    private static final String DEV_KEY = "dev-seulement-a-remplacer";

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
    InvoiceStorage invoiceStorage;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private record Shop(UUID id, String slug, String owner) {}

    private Shop createShop() throws Exception {
        UUID account = UUID.randomUUID();
        String slug = "pay-" + UUID.randomUUID().toString().substring(0, 8);
        var created = send("POST", "/shops", """
                {"name":"Chez Awa","slug":"%s","category":"FOOD","template":"GROCERY","country":"CI"}
                """.formatted(slug), tokens.customer(account));
        assertThat(created.statusCode()).isEqualTo(201);
        UUID id = UUID.fromString(json.readTree(created.body()).get("id").asString());
        Shop shop = new Shop(id, slug, tokens.owner(account, id));
        send("PUT", "/shops/" + id + "/legal", LEGAL, shop.owner());
        return shop;
    }

    @Test
    void theClickOpensOneChargeAndAPaymentEndsTheTrialOnce() throws Exception {
        Shop shop = createShop();

        var first = send("POST", "/shops/" + shop.id() + "/subscription/checkout", CHECKOUT, shop.owner());
        var second = send("POST", "/shops/" + shop.id() + "/subscription/checkout", CHECKOUT, shop.owner());

        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        JsonNode checkout = json.readTree(first.body());
        UUID chargeId = UUID.fromString(checkout.get("chargeId").asString());
        assertThat(checkout.get("grossAmount").asLong()).isEqualTo(5153);
        assertThat(checkout.get("feeAmount").asLong()).isEqualTo(153);
        assertThat(checkout.get("status").asString()).isEqualTo("OPEN");
        assertThat(checkout.get("paymentToken").asString()).hasSize(45);
        assertThat(json.readTree(second.body()).get("chargeId").asString()).isEqualTo(chargeId.toString());
        assertThat(count(shop, "select count(*) from subscriptions.charges where shop_id = ? and status = 'OPEN'"))
                .isEqualTo(1);
        List<JsonNode> requests = awaitingPayments(shop);
        assertThat(requests).as("un événement par clic").hasSize(2);
        assertFollowsSchema(requests.getFirst(), "commerce.subscription.awaiting-payment.v1.json");
        assertThat(requests.getFirst().get("chargeId").asString()).isEqualTo(chargeId.toString());
        assertThat(send("GET", "/shops/" + shop.id() + "/subscription/checkout", null, shop.owner())
                        .body())
                .contains("\"status\":\"OPEN\"");

        assertThat(send(
                                "POST",
                                "/shops/" + shop.id() + "/subscription/checkout",
                                "{\"planCode\":\"ESSENTIEL\",\"expectedGrossAmount\":5000}",
                                shop.owner())
                        .body())
                .contains("subscription.amount-changed");
        assertThat(send(
                                "POST",
                                "/shops/" + shop.id() + "/subscription/checkout",
                                CHECKOUT,
                                tokens.owner(UUID.randomUUID(), UUID.randomUUID()))
                        .statusCode())
                .isEqualTo(403);

        UUID payment = UUID.randomUUID();
        String confirmed = confirmed(shop, chargeId, payment);
        publish(confirmed);
        awaitStatus(shop, "ACTIVE");
        assertInvoice(shop, payment);

        JsonNode subscription = json.readTree(send("GET", "/shops/" + shop.id() + "/subscription", null, shop.owner())
                .body());
        assertThat(subscription.get("publishable").asBoolean()).isTrue();
        assertThat(send("POST", "/shops/" + shop.id() + "/publish", null, shop.owner())
                        .statusCode())
                .isEqualTo(200);
        assertThat(inShop(
                        shop,
                        () -> jdbc.queryForObject(
                                "select status || '/' || payment_id from subscriptions.charges where id = ?",
                                String.class,
                                chargeId)))
                .isEqualTo("PAID/" + payment);
        Instant periodEnd = instant(shop, "current_period_end");

        // Le même événement livré deux fois ne change rien ; un second paiement de la même échéance donne un mois en
        // crédit.
        publish(confirmed);
        publish(confirmed(shop, chargeId, UUID.randomUUID()));
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(
                                count(shop, "select credit_periods from subscriptions.subscriptions where shop_id = ?"))
                        .isEqualTo(1));
        assertThat(instant(shop, "current_period_end")).isEqualTo(periodEnd);
        assertThat(events(shop)).containsExactly("TRIAL_STARTED", "PAID", "DOUBLE_PAYMENT");
        assertThat(send("POST", "/shops/" + shop.id() + "/subscription/checkout", CHECKOUT, shop.owner())
                        .body())
                .as("rien à payer d'avance hors de la fenêtre de renouvellement")
                .contains("subscription.not-due");
    }

    @Test
    void aPausedShopPaysAndComesBackOnline() throws Exception {
        Shop shop = createShop();
        UUID charge = checkout(shop);
        publish(confirmed(shop, charge, UUID.randomUUID()));
        awaitStatus(shop, "ACTIVE");
        send("POST", "/shops/" + shop.id() + "/publish", null, shop.owner());

        jdbc.update("""
                update subscriptions.subscriptions
                set current_period_end = now() - interval '9 days', next_action_at = now() - interval '9 days'
                where shop_id = ?
                """, shop.id());
        awaitStatus(shop, "PAUSED");
        assertThat(send("GET", "/public/shops/" + shop.slug() + "/products", null, null)
                        .statusCode())
                .isEqualTo(404);

        UUID second = checkout(shop);
        assertThat(second).isNotEqualTo(charge);
        publish(confirmed(shop, second, UUID.randomUUID()));
        awaitStatus(shop, "ACTIVE");

        assertThat(send("GET", "/public/shops/" + shop.slug() + "/products", null, null)
                        .statusCode())
                .isEqualTo(200);
        assertThat(events(shop)).containsExactly("TRIAL_STARTED", "PAID", "PAST_DUE", "PAUSED", "PAID");
        assertThat(count(shop, "select count(*) from subscriptions.charges where shop_id = ? and status = 'PAID'"))
                .isEqualTo(2);
    }

    @Test
    void theRenewalOpensFiveDaysBeforeTheEndAndTheSignedLinkPaysThatPeriodOnly() throws Exception {
        Shop shop = createShop();
        publish(confirmed(shop, checkout(shop), UUID.randomUUID()));
        awaitStatus(shop, "ACTIVE");
        int requestsBefore = awaitingPayments(shop).size();
        Instant end = Instant.now().plus(Duration.ofDays(4)).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        jdbc.update("""
                update subscriptions.subscriptions
                set current_period_end = ?, next_action_at = now() - interval '1 minute' where shop_id = ?
                """, java.sql.Timestamp.from(end), shop.id());

        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(count(
                                shop,
                                "select count(*) from subscriptions.charges where shop_id = ? and status = 'OPEN'"))
                        .isEqualTo(1));
        assertThat(inShop(
                                shop,
                                () -> jdbc.queryForObject(
                                        "select period_start from subscriptions.charges where shop_id = ? and status = 'OPEN'",
                                        java.sql.Timestamp.class,
                                        shop.id()))
                        .toInstant())
                .isEqualTo(end);
        assertThat(awaitingPayments(shop))
                .as("rien n'est demandé à Paiements à l'avance")
                .hasSize(requestsBefore);
        assertThat(events(shop)).endsWith("RENEWAL_OPENED");

        String link = renewalToken(shop.id(), end);
        JsonNode page = json.readTree(
                send("GET", "/public/renewals/" + link, null, null).body());
        assertThat(page.get("grossAmount").asLong()).isEqualTo(5153);
        assertThat(page.has("shopId")).isFalse();
        var checkout = send("POST", "/public/renewals/" + link + "/checkout", null, null);
        assertThat(checkout.statusCode()).as(checkout.body()).isEqualTo(200);
        UUID chargeId =
                UUID.fromString(json.readTree(checkout.body()).get("chargeId").asString());
        assertThat(awaitingPayments(shop)).hasSize(requestsBefore + 1);
        assertThat(awaitingPayments(shop).getLast().get("periodStart").asString())
                .isEqualTo(end.toString());

        assertThat(send("GET", "/public/renewals/" + renewalToken(shop.id(), end.plusSeconds(1)), null, null)
                        .statusCode())
                .as("une autre période n'est pas due")
                .isEqualTo(404);
        assertThat(send(
                                "GET",
                                "/public/renewals/" + link.substring(0, 33) + (link.charAt(33) == 'A' ? "B" : "A")
                                        + link.substring(34),
                                null,
                                null)
                        .statusCode())
                .as("jeton falsifié")
                .isEqualTo(404);

        publish(confirmed(shop, chargeId, UUID.randomUUID()));
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(
                        () -> assertThat(instant(shop, "current_period_end")).isAfter(end.plus(Duration.ofDays(25))));
        assertThat(instant(shop, "current_period_start")).isEqualTo(end);
        assertThat(send("GET", "/public/renewals/" + link, null, null).statusCode())
                .as("période payée : le lien ne mène plus nulle part")
                .isEqualTo(404);
    }

    /** La facture de la période payée : listée, annoncée, téléchargeable par le seul propriétaire. */
    private void assertInvoice(Shop shop, UUID payment) throws Exception {
        String path = "/shops/" + shop.id() + "/invoices";
        JsonNode invoice =
                json.readTree(send("GET", path, null, shop.owner()).body()).get(0);
        assertThat(invoice.get("number").asString()).matches("BTK-\\d{4}-\\d{6}");
        assertThat(invoice.get("totalAmount").asLong()).isEqualTo(5153);
        assertThat(invoice.get("currency").asString()).isEqualTo("XOF");
        String pdf = path + "/" + invoice.get("id").asString() + "/pdf";

        assertThat(send("GET", path, null, tokens.owner(UUID.randomUUID(), UUID.randomUUID()))
                        .statusCode())
                .isEqualTo(403);
        assertThat(send("GET", pdf, null, tokens.owner(UUID.randomUUID(), UUID.randomUUID()))
                        .statusCode())
                .isEqualTo(403);
        assertThat(send("GET", path + "/" + UUID.randomUUID() + "/pdf", null, shop.owner())
                        .statusCode())
                .isEqualTo(404);

        // Le PDF est rangé juste après la validation ; Commerce le sert lui-même en pièce jointe.
        when(invoiceStorage.read(anyString())).thenReturn("%PDF-essai".getBytes(StandardCharsets.UTF_8));
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            var download = send("GET", pdf, null, shop.owner());
            assertThat(download.statusCode()).as(download.body()).isEqualTo(200);
            assertThat(download.headers().firstValue("Content-Type")).contains("application/pdf");
            assertThat(download.headers().firstValue("Content-Disposition"))
                    .hasValueSatisfying(value -> assertThat(value).startsWith("attachment"));
            assertThat(download.body()).isEqualTo("%PDF-essai");
        });
        verify(invoiceStorage).write(startsWith("invoices/"), any());

        List<JsonNode> announced = jdbc
                .queryForList(
                        "select payload::text from subscriptions.outbox_events where shop_id = ?"
                                + " and type = 'commerce.subscription.invoice-issued'",
                        String.class,
                        shop.id())
                .stream()
                .map(json::readTree)
                .toList();
        assertThat(announced).hasSize(1);
        assertThat(announced.getFirst().get("number").asString())
                .isEqualTo(invoice.get("number").asString());
        assertThat(announced.getFirst().get("shopName").asString()).isEqualTo("Chez Awa");
        assertThat(announced.getFirst().get("merchant").get("phone").asString()).isEqualTo("+2250712345678");
        assertThat(announced.getFirst().has("pdfUrl")).isFalse();
    }

    private UUID checkout(Shop shop) throws Exception {
        var response = send("POST", "/shops/" + shop.id() + "/subscription/checkout", CHECKOUT, shop.owner());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return UUID.fromString(json.readTree(response.body()).get("chargeId").asString());
    }

    /** Signature indépendante du code de Commerce : le format du lien est un contrat. */
    private static String renewalToken(UUID shopId, Instant periodStart) throws Exception {
        byte[] payload = ByteBuffer.allocate(24)
                .putLong(shopId.getMostSignificantBits())
                .putLong(shopId.getLeastSignificantBits())
                .putLong(periodStart.getEpochSecond())
                .array();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(DEV_KEY.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        var encoder = Base64.getUrlEncoder().withoutPadding();
        return encoder.encodeToString(payload) + "." + encoder.encodeToString(Arrays.copyOf(mac.doFinal(payload), 16));
    }

    private String confirmed(Shop shop, UUID charge, UUID payment) {
        return """
                {"id":"%s","type":"payments.payment.confirmed","version":1,"occurredAt":"%s","shopId":"%s",
                 "correlationId":"test","data":{"paymentId":"%s","orderId":"%s","provider":"WAVE","amount":5000,
                 "currency":"XOF","providerReference":"tx-1","grossAmount":5153,"purpose":"SUBSCRIPTION","late":false}}
                """.formatted(UUID.randomUUID(), Instant.now(), shop.id(), payment, charge);
    }

    private void publish(String event) {
        String type = json.readTree(event).get("type").asString();
        rabbit.send(
                "butiki.payments", type, new Message(event.getBytes(StandardCharsets.UTF_8), new MessageProperties()));
    }

    private List<JsonNode> awaitingPayments(Shop shop) {
        return jdbc
                .queryForList(
                        "select payload::text from subscriptions.outbox_events where shop_id = ?"
                                + " and type = 'commerce.subscription.awaiting-payment' order by occurred_at",
                        String.class,
                        shop.id())
                .stream()
                .map(json::readTree)
                .toList();
    }

    private void assertFollowsSchema(JsonNode data, String file) throws Exception {
        JsonNode schema = json.readTree(Files.readString(Path.of("..", "..", "..", "contracts", "events", file)));
        assertThat(data.propertyNames())
                .containsExactlyInAnyOrderElementsOf(schema.get("properties").propertyNames());
    }

    private void awaitStatus(Shop shop, String status) {
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(
                                json.readTree(send("GET", "/shops/" + shop.id() + "/subscription", null, shop.owner())
                                                .body())
                                        .get("status")
                                        .asString())
                        .isEqualTo(status));
    }

    private Instant instant(Shop shop, String column) {
        return jdbc.queryForObject(
                        "select " + column + " from subscriptions.subscriptions where shop_id = ?",
                        java.sql.Timestamp.class,
                        shop.id())
                .toInstant();
    }

    private long count(Shop shop, String sql) {
        return inShop(shop, () -> jdbc.queryForObject(sql, Long.class, shop.id()));
    }

    /** Les échéances et le journal sont sous Row-Level Security : on les lit dans le contexte de la boutique. */
    private List<String> events(Shop shop) {
        return inShop(
                shop,
                () -> jdbc.queryForList(
                        "select type from subscriptions.subscription_events where shop_id = ? order by position",
                        String.class,
                        shop.id()));
    }

    private <T> T inShop(Shop shop, Supplier<T> work) {
        return ShopContext.run(shop.id(), () -> transactions.execute(tx -> work.get()));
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
