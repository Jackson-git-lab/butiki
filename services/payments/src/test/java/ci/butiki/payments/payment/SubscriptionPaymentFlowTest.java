package ci.butiki.payments.payment;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.payments.TestcontainersConfiguration;
import ci.butiki.payments.secrets.SecretCipher;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Du paiement d'une échéance d'abonnement à son résultat : la demande part avec la clé de Butiki, jamais avec celle du
 * commerçant, contre un faux Jèko, avec PostgreSQL et RabbitMQ réels.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.payments.consumers.enabled=true",
            "butiki.payments.jeko.simulator=true",
            "butiki.payments.jeko.max-attempts=1",
            "butiki.payments.jeko.read-timeout=1s",
            "butiki.payments.platform.CI.currency=XOF",
            "butiki.payments.platform.CI.api-key-id=id-butiki",
            "butiki.payments.platform.CI.api-key=cle-butiki",
            "butiki.payments.platform.CI.store-id=magasin-butiki",
            "butiki.payments.platform.CI.webhook-secret=secret-butiki",
            "butiki.payments.platform.CI.max-collection-rate-bps=150",
            "butiki.payments.platform.CI.max-payout-rate-bps=150"
        })
@Import(TestcontainersConfiguration.class)
// Ses consommateurs ne doivent pas prendre les messages des autres tests.
@DirtiesContext
class SubscriptionPaymentFlowTest {

    private static final String REQUESTS = "/partner_api/payment_requests";

    @RegisterExtension
    static final WireMockExtension JEKO = WireMockExtension.newInstance().build();

    @DynamicPropertySource
    static void jeko(DynamicPropertyRegistry registry) {
        registry.add("butiki.payments.jeko.base-url", JEKO::baseUrl);
    }

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SecretCipher cipher;

    @Autowired
    RabbitTemplate rabbit;

    @Autowired
    PaymentCheckJob job;

    @Autowired
    PaymentTokens tokens;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private UUID shopId;
    private UUID chargeId;

    @BeforeEach
    void shopWithItsOwnAccount() {
        jdbc.update("update payments.payments set next_check_at = null");
        shopId = UUID.randomUUID();
        chargeId = UUID.randomUUID();
        // Le commerçant a un compte prêt : sa clé ne doit pourtant jamais servir à payer son abonnement.
        var keyId = cipher.encrypt("id-marchand", shopId, "api_key_id_enc");
        var key = cipher.encrypt("cle-marchande", shopId, "api_key_enc");
        jdbc.update("""
                insert into payments.merchant_accounts (shop_id, country, business_name, status, provider_store_id,
                    api_key_id_enc, api_key_enc, secret_key_version, payout_contact_id, payout_number_enc,
                    payout_number_hash, payout_number_masked)
                values (?, 'CI', 'Chez Awa', 'READY', ?, ?, ?, ?, 'contact-1', ?, 'empreinte', '+225********04')
                """, shopId, "magasin-" + shopId, keyId.data(), key.data(), key.keyVersion(), new byte[] {1});
        JEKO.stubFor(post(REQUESTS).willReturn(request("jeko-1-" + chargeId, "pending", null)));
        stubRead("jeko-1-" + chargeId, "pending", null);
    }

    @Test
    void theSubscriptionIsRequestedWithTheKeyOfButikiThenConfirmed() throws Exception {
        publish(charge(Map.of()));
        awaitStatus("REQUESTED");

        JEKO.verify(postRequestedFor(urlEqualTo(REQUESTS))
                .withHeader("X-API-KEY", equalTo("cle-butiki"))
                .withHeader("X-API-KEY-ID", equalTo("id-butiki"))
                .withRequestBody(matchingJsonPath("$.amountCents", equalTo("515300")))
                .withRequestBody(matchingJsonPath(
                        "$.paymentDetails.data.successUrl",
                        equalTo("https://pro.butiki.ci/r/retour?t=" + tokens.issue(chargeId)))));
        assertThat(column("purpose")).isEqualTo("SUBSCRIPTION");
        assertThat(column("platform_country")).isEqualTo("CI");
        assertThat(column("order_number")).isEqualTo("Essentiel, 3 déc. – 2 janv.");

        var view = body(call("GET", ""));
        assertThat(view.get("status").asString()).isEqualTo("REQUESTED");
        assertThat(view.get("grossAmount").asLong()).isEqualTo(5_153);

        stubRead("jeko-1-" + chargeId, "success", 515_300L);
        due();
        job.checkDue();

        assertThat(column("status")).isEqualTo("SUCCEEDED");
        JsonNode confirmed = published("payments.payment.confirmed");
        assertThat(confirmed.get("purpose").asString()).isEqualTo("SUBSCRIPTION");
        assertThat(confirmed.get("orderId").asString()).isEqualTo(chargeId.toString());
        assertThat(confirmed.get("amount").asLong()).isEqualTo(5_000);
        assertFollowsSchema(confirmed, "payments.payment.confirmed.v1.json");
        JEKO.verify(1, postRequestedFor(urlEqualTo(REQUESTS)));
    }

    @Test
    void aSecondClickAfterAFailureStartsANewAttemptButNotWhileOneIsOpen() throws Exception {
        publish(charge(Map.of()));
        awaitStatus("REQUESTED");

        // Un autre clic pendant que le paiement est ouvert ne crée rien.
        publish(charge(Map.of()));
        JEKO.verify(1, postRequestedFor(urlEqualTo(REQUESTS)));
        assertThat(attempts()).isEqualTo(1);

        stubRead("jeko-1-" + chargeId, "error", null);
        due();
        job.checkDue();
        assertThat(column("status")).isEqualTo("FAILED");
        JsonNode failed = published("payments.payment.failed");
        assertThat(failed.get("purpose").asString()).isEqualTo("SUBSCRIPTION");
        assertFollowsSchema(failed, "payments.payment.failed.v1.json");

        JEKO.stubFor(post(REQUESTS).willReturn(request("jeko-2-" + chargeId, "pending", null)));
        publish(charge(Map.of()));
        await(() -> attempts() == 2);
        awaitStatus("REQUESTED");
        assertThat(column("attempt")).isEqualTo("2");
    }

    @Test
    void aCountryWithoutAnAccountGoesToTheDeadLetterQueue() {
        publish(charge(Map.of("country", "SN")));

        var dead = rabbit.receive(SubscriptionPaymentMessaging.QUEUE + ".dlq", 10_000);
        assertThat(dead).isNotNull();
        assertThat(new String(dead.getBody(), StandardCharsets.UTF_8)).contains(chargeId.toString());
        assertThat(attempts()).isZero();
    }

    @Test
    void anAmountAboveTheLimitsOfTheAccountIsRefused() {
        publish(charge(Map.of("collectionRateBps", 900)));

        assertThat(rabbit.receive(SubscriptionPaymentMessaging.QUEUE + ".dlq", 10_000))
                .isNotNull();
        assertThat(attempts()).isZero();
    }

    @Test
    void theWebhookOfButikiIsCheckedWithItsOwnSecretAndStoredWithoutShop() throws Exception {
        byte[] body = "{\"transactionDetails\":{\"reference\":\"P1\"}}".getBytes(StandardCharsets.UTF_8);

        assertThat(webhook("CI", body, sign(body, "autre-secret")).statusCode()).isEqualTo(401);
        // Un pays sans compte de Butiki n'a aucun secret : rien ne peut le signer.
        assertThat(webhook("SN", body, sign(body, "secret-butiki")).statusCode())
                .isEqualTo(401);
        assertThat(inbox()).isZero();

        assertThat(webhook("CI", body, sign(body, "secret-butiki")).statusCode())
                .isEqualTo(200);

        assertThat(inbox()).isEqualTo(1);
    }

    private int inbox() {
        return jdbc.queryForObject(
                "select count(*) from payments.webhook_inbox where shop_id = '00000000-0000-0000-0000-000000000000'"
                        + " and body->'transactionDetails'->>'reference' = 'P1'",
                Integer.class);
    }

    private HttpResponse<String> webhook(String country, byte[] body, String signature) throws Exception {
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/webhooks/jeko/platform/" + country))
                .header("Jeko-Signature", signature)
                .header("Jeko-Event", "TRANSACTION_COMPLETED")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static String sign(byte[] body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body));
    }

    private Map<String, Object> charge(Map<String, Object> changes) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("chargeId", chargeId.toString());
        data.put("label", "Essentiel, 3 déc. – 2 janv.");
        data.put("planCode", "ESSENTIEL");
        data.put("periodStart", "2026-12-03T00:00:00Z");
        data.put("periodEnd", "2027-01-03T00:00:00Z");
        data.put("merchantAmount", 5_000);
        data.put("feeAmount", 153);
        data.put("grossAmount", 5_153);
        data.put("currency", "XOF");
        data.put("collectionRateBps", 150);
        data.put("payoutRateBps", 150);
        data.put("country", "CI");
        data.putAll(changes);
        return data;
    }

    private void publish(Map<String, Object> data) {
        String event = json.writeValueAsString(Map.of(
                "id",
                UUID.randomUUID().toString(),
                "type",
                SubscriptionPaymentMessaging.KEY,
                "version",
                1,
                "occurredAt",
                Instant.now().toString(),
                "shopId",
                shopId.toString(),
                "correlationId",
                "test",
                "data",
                data));
        rabbit.convertAndSend("butiki.commerce", SubscriptionPaymentMessaging.KEY, event);
    }

    private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder request(
            String id, String status, Long paidCents) {
        String transaction = paidCents == null ? "" : """
                ,"transaction":{"id":"tx-1","type":"payment","status":"success",
                  "amount":{"amount":%d,"currency":"XOF"},"fees":{"amount":7800,"currency":"XOF"},
                  "counterpartIdentifier":"+2250700000099"}""".formatted(paidCents);
        return okJson("""
                {"id":"%s","status":"%s","redirectUrl":"https://pay.jeko.africa/x"%s}""".formatted(id, status, transaction));
    }

    private static void stubRead(String id, String status, Long paidCents) {
        JEKO.stubFor(get(REQUESTS + "/" + id).willReturn(request(id, status, paidCents)));
    }

    private void due() {
        jdbc.update("update payments.payments set next_check_at = now() where shop_id = ?", shopId);
    }

    private void awaitStatus(String status) {
        await(() -> jdbc.queryForObject(
                        "select count(*) from payments.payments where shop_id = ? and status = ?"
                                + " and locked_until is null",
                        Integer.class,
                        shopId,
                        status)
                > 0);
    }

    private int attempts() {
        return jdbc.queryForObject("select count(*) from payments.payments where shop_id = ?", Integer.class, shopId);
    }

    private static void await(BooleanSupplier condition) {
        long end = System.nanoTime() + 20_000_000_000L;
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("délai dépassé").isLessThan(end);
            Thread.onSpinWait();
        }
    }

    /** Valeur de la colonne pour le dernier essai. */
    private String column(String name) {
        return jdbc.queryForObject(
                "select " + name + "::text from payments.payments where shop_id = ? order by attempt desc limit 1",
                String.class,
                shopId);
    }

    private JsonNode published(String type) {
        return json.readTree(jdbc.queryForObject(
                "select payload::text from payments.outbox_events where shop_id = ? and type = ?",
                String.class,
                shopId,
                type));
    }

    private void assertFollowsSchema(JsonNode data, String file) throws Exception {
        JsonNode schema = json.readTree(Files.readString(Path.of("..", "..", "contracts", "events", file)));
        assertThat(data.propertyNames())
                .containsExactlyInAnyOrderElementsOf(schema.get("properties").propertyNames());
    }

    private HttpResponse<String> call(String method, String suffix) throws Exception {
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/payments/public/" + tokens.issue(chargeId) + suffix))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }
}
