package ci.butiki.payments.payment;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.payments.TestcontainersConfiguration;
import ci.butiki.payments.secrets.SecretCipher;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** De l'événement de commande au résultat du paiement, contre un faux Jèko, avec PostgreSQL et RabbitMQ réels. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.payments.consumers.enabled=true",
            "butiki.payments.jeko.simulator=true",
            "butiki.payments.jeko.max-attempts=1",
            "butiki.payments.jeko.read-timeout=1s"
        })
@Import(TestcontainersConfiguration.class)
// Ses consommateurs ne doivent pas prendre les messages des autres tests.
@DirtiesContext
class PaymentFlowTest {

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
    private UUID orderId;

    @BeforeEach
    void readyShop() {
        // La file de traitement est commune : les paiements des autres tests ne doivent plus être relus.
        jdbc.update("update payments.payments set next_check_at = null");
        shopId = UUID.randomUUID();
        orderId = UUID.randomUUID();
        var keyId = cipher.encrypt("id-marchand", shopId, "api_key_id_enc");
        var key = cipher.encrypt("valeur-marchande", shopId, "api_key_enc");
        jdbc.update("""
                insert into payments.merchant_accounts (shop_id, country, business_name, status, provider_store_id,
                    api_key_id_enc, api_key_enc, secret_key_version, payout_contact_id, payout_number_enc,
                    payout_number_hash, payout_number_masked)
                values (?, 'CI', 'Chez Awa', 'READY', ?, ?, ?, ?, 'contact-1', ?, 'empreinte', '+225********04')
                """, shopId, "magasin-" + shopId, keyId.data(), key.data(), key.keyVersion(), new byte[] {1});
        JEKO.stubFor(post(REQUESTS).willReturn(request("jeko-" + orderId, "pending", null)));
        stubRead("jeko-" + orderId, "pending", null);
    }

    @Test
    void paymentIsRequestedThenConfirmedByReading() throws Exception {
        var event = publish(order(Map.of()));
        awaitStatus("REQUESTED");

        String reference = column("reference");
        assertThat(reference).matches("P[0-9a-f]{32}");
        String back = "https://chez-awa.butiki.ci/paiement/" + tokens.issue(orderId);
        JEKO.verify(postRequestedFor(urlEqualTo(REQUESTS))
                .withHeader("X-API-KEY", equalTo("valeur-marchande"))
                .withRequestBody(matchingJsonPath("$.amountCents", equalTo("1041100")))
                .withRequestBody(matchingJsonPath("$.reference", equalTo(reference)))
                .withRequestBody(matchingJsonPath("$.paymentDetails.data.successUrl", equalTo(back))));

        var view = body(call("GET", ""));
        assertThat(view.get("status").asString()).isEqualTo("REQUESTED");
        assertThat(view.get("redirectUrl").asString()).isEqualTo("https://pay.jeko.africa/x");
        assertThat(view.get("grossAmount").asLong()).isEqualTo(10_411);
        assertThat(view.get("feeAmount").asLong()).isEqualTo(411);
        assertThat(view.get("retryable").asBoolean()).isFalse();

        // Le même événement une seconde fois ne crée rien.
        send(event);

        stubRead("jeko-" + orderId, "success", 1_041_100L);
        due();
        job.checkDue();

        assertThat(column("status")).isEqualTo("SUCCEEDED");
        assertThat(column("payer_number_masked")).isEqualTo("+225********99");
        assertThat(jdbc.queryForObject(
                        "select encode(payer_number_enc, 'escape') from payments.payments where shop_id = ?",
                        String.class,
                        shopId))
                .doesNotContain("0700000099");
        assertThat(body(call("GET", "")).get("redirectUrl").isNull()).isTrue();
        JsonNode confirmed = published("payments.payment.confirmed");
        assertThat(confirmed.get("amount").asLong()).isEqualTo(10_000);
        assertThat(confirmed.get("grossAmount").asLong()).isEqualTo(10_411);
        assertThat(confirmed.get("late").asBoolean()).isFalse();
        assertFollowsSchema(confirmed, "payments.payment.confirmed.v1.json");
        assertThat(journal()).containsExactly("CREATED", "REQUESTED", "SUCCEEDED");
        JEKO.verify(1, postRequestedFor(urlEqualTo(REQUESTS)));

        assertThatThrownBy(() -> jdbc.update("delete from payments.payment_events where shop_id = ?", shopId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void aTimedOutRequestIsSentAgainWithTheSameReference() throws Exception {
        JEKO.stubFor(post(REQUESTS)
                .inScenario("delai")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(request("jeko-perdu", "pending", null).withFixedDelay(3_000))
                .willSetStateTo("recue"));
        JEKO.stubFor(post(REQUESTS)
                .inScenario("delai")
                .whenScenarioStateIs("recue")
                .willReturn(aResponse()
                        .withStatus(409)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"payment_request_exists_with_reference\"}"))
                .willSetStateTo("libre"));
        publish(order(Map.of()));
        await(() -> count("check_count = 1 and locked_until is null"));
        assertThat(column("status")).isEqualTo("CREATED");
        String reference = column("reference");

        due();
        job.checkDue();

        // La demande existait : son lien est perdu, personne ne peut la payer.
        assertThat(column("status")).isEqualTo("REQUEST_FAILED");
        JEKO.verify(
                2,
                postRequestedFor(urlEqualTo(REQUESTS))
                        .withRequestBody(matchingJsonPath("$.reference", equalTo(reference))));
        JsonNode failed = published("payments.payment.failed");
        assertThat(failed.get("reason").asString()).isEqualTo("PROVIDER_ERROR");
        assertThat(failed.get("retryable").asBoolean()).isTrue();
        assertFollowsSchema(failed, "payments.payment.failed.v1.json");

        JEKO.stubFor(post(REQUESTS)
                .inScenario("delai")
                .whenScenarioStateIs("libre")
                .willReturn(request("jeko-" + orderId, "pending", null)));
        var retried = body(call("POST", "/attempts"));
        assertThat(retried.get("status").asString()).isEqualTo("REQUESTED");
        assertThat(column("reference")).isNotEqualTo(reference);
        assertThat(column("attempt")).isEqualTo("2");
    }

    @Test
    void afterAFailureTheCustomerTriesAgain() throws Exception {
        publish(order(Map.of()));
        awaitStatus("REQUESTED");
        stubRead("jeko-" + orderId, "error", null);
        // Une lecture ancienne : le statut public relit tout de suite.
        jdbc.update("update payments.payments set last_checked_at = now() - interval '1 minute'");

        var view = body(call("GET", ""));
        assertThat(view.get("status").asString()).isEqualTo("FAILED");
        assertThat(view.get("retryable").asBoolean()).isTrue();
        assertThat(published("payments.payment.failed").get("reason").asString())
                .isEqualTo("DECLINED");

        JEKO.stubFor(post(REQUESTS).willReturn(request("jeko-2-" + orderId, "pending", null)));
        assertThat(body(call("POST", "/attempts")).get("status").asString()).isEqualTo("REQUESTED");
        // Essai déjà ouvert : rendu tel quel.
        assertThat(body(call("POST", "/attempts")).get("status").asString()).isEqualTo("REQUESTED");
        JEKO.verify(2, postRequestedFor(urlEqualTo(REQUESTS)));
    }

    @Test
    void anUnpaidPaymentExpiresAndCanStillArriveLate() throws Exception {
        publish(order(Map.of()));
        awaitStatus("REQUESTED");
        pastDeadline();
        job.checkDue();

        assertThat(column("status")).isEqualTo("EXPIRED");
        assertThat(published("payments.payment.failed").get("reason").asString())
                .isEqualTo("EXPIRED");
        var view = body(call("GET", ""));
        assertThat(view.get("redirectUrl").isNull()).isTrue();
        assertThat(view.get("retryable").asBoolean()).isFalse();
        var refused = call("POST", "/attempts");
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(body(refused).get("code").asString()).isEqualTo("payment.not-retryable");

        stubRead("jeko-" + orderId, "success", 1_041_100L);
        due();
        job.checkDue();

        assertThat(column("status")).isEqualTo("SUCCEEDED");
        assertThat(published("payments.payment.confirmed").get("late").asBoolean())
                .isTrue();
    }

    @Test
    void aCancelledOrderCanNoLongerBePaid() throws Exception {
        publish(order(Map.of()));
        awaitStatus("REQUESTED");
        stubRead("jeko-" + orderId, "error", null);
        due();
        job.checkDue();
        assertThat(body(call("GET", "")).get("retryable").asBoolean()).isTrue();

        cancel();

        assertThat(body(call("GET", "")).get("retryable").asBoolean()).isFalse();
        assertThat(call("POST", "/attempts").statusCode()).isEqualTo(409);
        JEKO.verify(1, postRequestedFor(urlEqualTo(REQUESTS)));
    }

    @Test
    void anOrderCancelledBeforeItsPaymentRequestIsNeverRequested() {
        cancel();

        publish(order(Map.of()));
        awaitStatus("REQUEST_FAILED");

        JEKO.verify(0, postRequestedFor(urlEqualTo(REQUESTS)));
    }

    /** Envoie l'annulation deux fois et attend qu'elle soit enregistrée. */
    private void cancel() {
        String event = json.writeValueAsString(Map.of(
                "id",
                UUID.randomUUID().toString(),
                "type",
                OrderCancellationMessaging.KEY,
                "version",
                1,
                "occurredAt",
                Instant.now().toString(),
                "shopId",
                shopId.toString(),
                "correlationId",
                "test",
                "data",
                Map.of("orderId", orderId.toString(), "reason", "MERCHANT")));
        rabbit.convertAndSend("butiki.commerce", OrderCancellationMessaging.KEY, event);
        rabbit.convertAndSend("butiki.commerce", OrderCancellationMessaging.KEY, event);
        await(() -> jdbc.queryForObject(
                        "select count(*) from payments.cancelled_orders where shop_id = ?", Integer.class, shopId)
                == 1);
    }

    @Test
    void anExpiredPaymentIsAbandonedAfterTheLastCheck() {
        publish(order(Map.of()));
        awaitStatus("REQUESTED");
        pastDeadline();
        job.checkDue();
        for (int check = 0; check < 5; check++) {
            assertThat(column("status")).isEqualTo("EXPIRED");
            due();
            job.checkDue();
        }

        assertThat(column("status")).isEqualTo("ABANDONED");
        assertThat(column("next_check_at")).isNull();
    }

    @Test
    void anotherAmountIsNeverConfirmed() {
        publish(order(Map.of()));
        awaitStatus("REQUESTED");
        stubRead("jeko-" + orderId, "success", 100_000L);
        due();
        job.checkDue();

        assertThat(column("status")).isEqualTo("AMOUNT_MISMATCH");
        assertThat(column("paid_amount")).isEqualTo("1000");
        assertThat(jdbc.queryForObject(
                        "select count(*) from payments.outbox_events where shop_id = ?", Integer.class, shopId))
                .isZero();
    }

    @Test
    void anOrderAboveTheMaximumRateGoesToTheDeadLetterQueue() {
        publish(order(Map.of("collectionRateBps", 900)));

        var dead = rabbit.receive(OrderPaymentMessaging.QUEUE + ".dlq", 10_000);
        assertThat(dead).isNotNull();
        assertThat(new String(dead.getBody(), StandardCharsets.UTF_8)).contains(orderId.toString());
        assertThat(count("true")).isFalse();
    }

    @Test
    void unknownLinksAreAllNotFoundThenSlowedDown() throws Exception {
        String unknown = tokens.issue(UUID.randomUUID());
        String forged = "AZOKbnwZcACAAAAAAACrzQ.AAAAAAAAAAAAAAAAAAAAAA";
        assertThat(lookup(unknown, "203.0.113.7").statusCode()).isEqualTo(404);
        for (int miss = 0; miss < PaymentStatusRateLimiter.MAX_MISSES; miss++) {
            assertThat(lookup(forged, "203.0.113.7").statusCode()).isEqualTo(404);
        }

        var slowed = lookup(forged, "203.0.113.7");

        assertThat(slowed.statusCode()).isEqualTo(429);
        assertThat(slowed.headers().firstValue("Retry-After")).isPresent();
        assertThat(body(slowed).get("code").asString()).isEqualTo("payment.too-many");
    }

    private Map<String, Object> order(Map<String, Object> changes) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", orderId.toString());
        data.put("orderNumber", "CA-0001");
        data.put("method", "WAVE");
        data.put("merchantAmount", 10_000);
        data.put("feeAmount", 411);
        data.put("grossAmount", 10_411);
        data.put("currency", "XOF");
        data.put("collectionRateBps", 250);
        data.put("payoutRateBps", 150);
        data.put("expiresAt", Instant.now().plus(15, ChronoUnit.MINUTES).toString());
        data.put("shopSlug", "chez-awa");
        data.put("shopHost", "chez-awa.butiki.ci");
        data.putAll(changes);
        return data;
    }

    private String publish(Map<String, Object> data) {
        String event = json.writeValueAsString(Map.of(
                "id",
                UUID.randomUUID().toString(),
                "type",
                OrderPaymentMessaging.KEY,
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
        send(event);
        return event;
    }

    private void send(String event) {
        rabbit.convertAndSend("butiki.commerce", OrderPaymentMessaging.KEY, event);
    }

    private static ResponseDefinitionBuilder request(String id, String status, Long paidCents) {
        String transaction = paidCents == null ? "" : """
                ,"transaction":{"id":"tx-1","type":"payment","status":"success",
                  "amount":{"amount":%d,"currency":"XOF"},"fees":{"amount":26100,"currency":"XOF"},
                  "counterpartIdentifier":"+2250700000099"}""".formatted(paidCents);
        return okJson("""
                {"id":"%s","status":"%s","redirectUrl":"https://pay.jeko.africa/x"%s}""".formatted(id, status, transaction));
    }

    private static void stubRead(String id, String status, Long paidCents) {
        JEKO.stubFor(get(REQUESTS + "/" + id).willReturn(request(id, status, paidCents)));
    }

    @Test
    void payerTraceIsKeptForThreeYearsOnly() {
        publish(order(Map.of()));
        awaitStatus("REQUESTED");
        stubRead("jeko-" + orderId, "success", 1_041_100L);
        due();
        job.checkDue();

        age("3 years' + interval '-1 day");
        job.anonymizePayers();
        assertThat(column("payer_number_hash")).isNotNull();
        assertThat(column("payer_number_masked")).isEqualTo("+225********99");

        age("3 years' + interval '1 day");
        job.anonymizePayers();
        assertThat(column("payer_number_hash")).isNull();
        assertThat(column("payer_number_masked")).isNull();
        assertThat(column("status")).isEqualTo("SUCCEEDED");
    }

    private void age(String interval) {
        jdbc.update(
                "update payments.payments set created_at = now() - (interval '" + interval + "') where shop_id = ?",
                shopId);
    }

    private void due() {
        jdbc.update("update payments.payments set next_check_at = now() where shop_id = ?", shopId);
    }

    private void pastDeadline() {
        jdbc.update("""
                update payments.payments set deadline_at = now() - interval '1 second',
                    expires_at = now() + interval '59 seconds', next_check_at = now()
                where shop_id = ?""", shopId);
    }

    private void awaitStatus(String status) {
        await(() -> count("status = '" + status + "' and locked_until is null"));
    }

    private boolean count(String condition) {
        return jdbc.queryForObject(
                        "select count(*) from payments.payments where shop_id = ? and " + condition,
                        Integer.class,
                        shopId)
                > 0;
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

    private List<String> journal() {
        return jdbc.queryForList(
                "select type from payments.payment_events where shop_id = ? order by position", String.class, shopId);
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
                        URI.create("http://localhost:" + port + "/payments/public/" + tokens.issue(orderId) + suffix))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> lookup(String token, String ip) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/payments/public/" + token))
                .header("X-Client-Ip", ip)
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }
}
