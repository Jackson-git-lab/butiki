package ci.butiki.payments.payout;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.payments.TestTokens;
import ci.butiki.payments.TestcontainersConfiguration;
import ci.butiki.payments.secrets.SecretCipher;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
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

/** De la commande payée au reversement, contre un faux Jèko, avec PostgreSQL et RabbitMQ réels. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.payments.consumers.enabled=true",
            "butiki.payments.jeko.simulator=true",
            "butiki.payments.jeko.max-attempts=1",
            "butiki.payments.jeko.read-timeout=5s"
        })
@Import({TestcontainersConfiguration.class, TestTokens.class})
// Ses consommateurs ne doivent pas prendre les messages des autres tests.
@DirtiesContext
class PayoutFlowTest {

    private static final String TRANSFERS = "/partner_api/transfers";
    private static final String TRANSACTIONS = "/partner_api/transactions";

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
    PayoutJob job;

    @Autowired
    Payouts payouts;

    @Autowired
    PayoutStore store;

    @Autowired
    TransferWebhookHandler webhooks;

    @Autowired
    TestTokens.Issuer issuer;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private UUID shopId;
    private UUID orderId;
    private UUID paymentId;

    @BeforeEach
    void paidOrder() {
        // La file de traitement est commune : les lignes des autres tests ne doivent plus être relues.
        jdbc.update("update payments.payouts set next_attempt_at = null");
        jdbc.update("update payments.payments set next_check_at = null");
        shopId = UUID.randomUUID();
        orderId = UUID.randomUUID();
        paymentId = UUID.randomUUID();
        var keyId = cipher.encrypt("id-marchand", shopId, "api_key_id_enc");
        var key = cipher.encrypt("valeur-marchande", shopId, "api_key_enc");
        jdbc.update("""
                insert into payments.merchant_accounts (shop_id, country, business_name, status, provider_store_id,
                    api_key_id_enc, api_key_enc, secret_key_version, payout_contact_id, payout_number_enc,
                    payout_number_hash, payout_number_masked)
                values (?, 'CI', 'Chez Awa', 'READY', ?, ?, ?, ?, 'contact-1', ?, 'empreinte', '+225********04')
                """, shopId, "magasin-" + shopId, keyId.data(), key.data(), key.keyVersion(), new byte[] {1});
        payment("SUCCEEDED");
    }

    @Test
    void aTransferWithoutFeesCompletesThePayout() {
        JEKO.stubFor(post(TRANSFERS).willReturn(okJson("""
                {"id":"wth-1","status":"success","amount":{"amount":1000000,"currency":"XOF"}}""")));

        publish(10_000);

        await(() -> jdbc.queryForObject(
                        "select count(*) from payments.payouts where shop_id = ? and status = 'PAID_OUT'",
                        Integer.class,
                        shopId)
                == 1);
    }

    @Test
    void afterARefusedRefundIsDeclaredTheCancelledPayoutLeavesAgain() {
        givePayerNumber();
        store.insert(shopId, paymentId).orElseThrow();
        JEKO.stubFor(post("/partner_api/contacts").willReturn(okJson("{\"id\":\"contact-payeur\"}")));
        JEKO.stubFor(post(TRANSFERS).willReturn(error(400, "transfer_refused")));
        refundOrder("TRANSFER_FROM_STORE", Map.of());
        awaitRefund("BLOCKED");
        awaitStatus("CANCELLED");

        refundOrder("DECLARED_BY_MERCHANT", Map.of("amount", 4_000, "declaredOn", "2026-12-09"));
        awaitRefund("DECLARED");
        awaitStatus("PENDING");
        accept("success");
        job.processDue();

        awaitStatus("PAID_OUT");
        // Le prix entier, au commerçant, même si le montant déclaré est plus petit.
        JEKO.verify(postRequestedFor(urlEqualTo(TRANSFERS))
                .withRequestBody(matchingJsonPath("$.contactId", equalTo("contact-1")))
                .withRequestBody(matchingJsonPath("$.amountCents", equalTo("1000000"))));
        assertThat(jdbc.queryForObject(
                        "select count(*) from payments.payment_events where shop_id = ? and type = 'PAYOUT_REOPENED'",
                        Integer.class,
                        shopId))
                .isEqualTo(1);
    }

    @Test
    void declaringARefundLeavesASentPayoutAlone() {
        givePayerNumber();
        store.insert(shopId, paymentId).orElseThrow();
        jdbc.update(
                "update payments.payouts set status = 'PAID_OUT', next_attempt_at = null where shop_id = ?", shopId);
        refundOrder("TRANSFER_FROM_STORE", Map.of());
        awaitRefund("BLOCKED");

        refundOrder("DECLARED_BY_MERCHANT", Map.of("amount", 10_000, "declaredOn", "2026-12-09"));
        awaitRefund("DECLARED");

        assertThat(jdbc.queryForObject(
                        "select status || ':' || version from payments.payouts where shop_id = ?",
                        String.class,
                        shopId))
                .isEqualTo("PAID_OUT:0");
        JEKO.verify(0, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    private void givePayerNumber() {
        var number = cipher.encrypt("+2250700000099", shopId, "payer_number_enc");
        jdbc.update(
                "update payments.payments set payer_number_enc = ?, secret_key_version = ? where shop_id = ?",
                number.data(),
                number.keyVersion(),
                shopId);
    }

    private void refundOrder(String mode, Map<String, Object> declared) {
        var data = new java.util.HashMap<String, Object>(declared);
        data.put("orderId", orderId.toString());
        data.put("orderNumber", "CA-0001");
        data.put("mode", mode);
        data.put("totalAmount", 10_000);
        data.put("currency", "XOF");
        data.put("paymentId", paymentId.toString());
        rabbit.convertAndSend(
                "butiki.commerce",
                "commerce.order.refunded",
                json.writeValueAsString(Map.of(
                        "id",
                        UUID.randomUUID().toString(),
                        "type",
                        "commerce.order.refunded",
                        "version",
                        1,
                        "shopId",
                        shopId.toString(),
                        "data",
                        data)));
    }

    private void awaitRefund(String status) {
        await(() -> jdbc.queryForObject(
                        "select count(*) from payments.refunds where shop_id = ? and status = ?"
                                + " and locked_until is null",
                        Integer.class,
                        shopId,
                        status)
                == 1);
    }

    @Test
    void thePriceGoesOnceToTheShopContact() {
        accept("success");
        String event = publish(10_000);
        awaitStatus("PAID_OUT");

        JEKO.verify(postRequestedFor(urlEqualTo(TRANSFERS))
                .withHeader("X-API-KEY", equalTo("valeur-marchande"))
                .withRequestBody(matchingJsonPath("$.contactId", equalTo("contact-1")))
                .withRequestBody(matchingJsonPath("$.storeId", equalTo("magasin-" + shopId)))
                .withRequestBody(matchingJsonPath("$.amountCents", equalTo("1000000")))
                .withRequestBody(matchingJsonPath("$.reference", equalTo(attempt("reference")))));
        assertThat(attempt("reference")).matches("V[0-9a-f]{32}");
        JsonNode completed = published("payments.payout.completed");
        assertThat(completed.get("amount").asLong()).isEqualTo(10_000);
        assertFollowsSchema(completed, "payments.payout.completed.v1.json");

        // Le même événement, puis le même fait sous un autre identifiant : rien de plus.
        send(event);
        publish(10_000);
        await(() -> jdbc.queryForObject(
                        "select count(*) from payments.processed_events where consumer = ?",
                        Integer.class,
                        OrderPaidMessaging.QUEUE)
                >= 2);
        job.processDue();

        assertThat(count("payments.payouts")).isEqualTo(1);
        assertThat(count("payments.payout_attempts")).isEqualTo(1);
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void anOrderWithoutASuccessfulOnlinePaymentIsNeverPaidOut() {
        accept("success");
        // Payée à la livraison : aucun paiement en ligne.
        orderId = UUID.randomUUID();
        publish(10_000);
        // Seulement un essai en ligne échoué.
        orderId = UUID.randomUUID();
        paymentId = UUID.randomUUID();
        payment("FAILED");
        publish(10_000);
        // Une commande payée en ligne, envoyée après : quand elle est traitée, les précédentes le sont aussi.
        orderId = UUID.randomUUID();
        paymentId = UUID.randomUUID();
        payment("SUCCEEDED");
        publish(10_000);
        awaitStatus("PAID_OUT");

        assertThat(count("payments.payouts")).isEqualTo(1);
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void anotherAmountThanTheOnePaidGoesToTheDeadLetterQueue() {
        publish(12_000);

        var dead = rabbit.receive(OrderPaidMessaging.QUEUE + ".dlq", 10_000);
        assertThat(dead).isNotNull();
        assertThat(new String(dead.getBody(), StandardCharsets.UTF_8)).contains(orderId.toString());
        assertThat(count("payments.payouts")).isZero();
        JEKO.verify(0, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void afterATimeoutTheSameRequestIsSentAgain() {
        JEKO.stubFor(post(TRANSFERS)
                .inScenario("delai")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(transfer("success").withFixedDelay(10_000))
                .willSetStateTo("recue"));
        JEKO.stubFor(post(TRANSFERS)
                .inScenario("delai")
                .whenScenarioStateIs("recue")
                .willReturn(error(409, "transfer_exists_with_reference")));
        publish(10_000);
        awaitStatus("UNKNOWN");
        String reference = attempt("reference");
        found(reference, "success");

        due();
        job.processDue();

        assertThat(column("status")).isEqualTo("PAID_OUT");
        assertThat(count("payments.payout_attempts")).isEqualTo(1);
        var sent = JEKO.findAll(postRequestedFor(urlEqualTo(TRANSFERS)));
        assertThat(sent).hasSize(2);
        assertThat(sent.get(1).getBodyAsString()).isEqualTo(sent.get(0).getBodyAsString());
    }

    @Test
    void aBalanceRefusalOnAResendNeverSettlesAnything() {
        failThenRefuse("insufficient_balance");
        publish(10_000);
        awaitStatus("UNKNOWN");
        String reference = attempt("reference");

        due();
        job.processDue();
        // Toujours introuvable bien plus tard : le premier transfert a pu vider le magasin.
        longAgo();
        due();
        job.processDue();

        assertThat(column("status")).isEqualTo("UNKNOWN");
        assertThat(attempt("status")).isEqualTo("OPEN");
        assertThat(attempt("reference")).isEqualTo(reference);
        assertThat(count("payments.payout_attempts")).isEqualTo(1);
        JEKO.verify(3, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void aRefusedResendDoesNotProveThatTheFirstOneFailed() throws Exception {
        failThenRefuse("transfer_failed");
        publish(10_000);
        awaitStatus("UNKNOWN");
        String reference = attempt("reference");

        due();
        job.processDue();
        assertThat(column("status")).isEqualTo("UNKNOWN");

        // Toujours introuvable bien plus tard : à l'équipe de trancher, le commerçant ne peut rien relancer.
        longAgo();
        due();
        job.processDue();

        assertThat(column("status")).isEqualTo("BLOCKED");
        assertThat(column("blocked_reason")).isEqualTo("REVIEW_REQUIRED");
        assertThat(attempt("status")).isEqualTo("OPEN");
        JsonNode blocked = published("payments.payout.blocked");
        assertThat(blocked.get("reason").asString()).isEqualTo("REVIEW_REQUIRED");
        var retry = call(
                "POST",
                "/shops/" + shopId + "/payouts/" + column("id") + "/retry",
                issuer.owner(UUID.randomUUID(), shopId));
        assertThat(retry.statusCode()).isEqualTo(409);
        assertThat(retry.body()).contains("payout.not-retryable");

        // Le transfert finit par apparaître : le reversement est fait, sans second envoi.
        found(reference, "success");
        assertThat(payouts.notified(shopId, reference, "wth-1")).isTrue();
        assertThat(column("status")).isEqualTo("PAID_OUT");
        assertThat(column("blocked_reason")).isNull();
        assertThat(count("payments.payout_attempts")).isEqualTo(1);
        // L'envoi et ses deux renvois, tous avec la même référence : rien de plus.
        JEKO.verify(3, postRequestedFor(urlEqualTo(TRANSFERS)));
        JEKO.verify(
                3,
                postRequestedFor(urlEqualTo(TRANSFERS))
                        .withRequestBody(matchingJsonPath("$.reference", equalTo(reference))));
    }

    @Test
    void anExpiredReservationIsTakenOverWithTheSameReference() {
        JEKO.stubFor(post(TRANSFERS).willReturn(aResponse().withStatus(500)));
        publish(10_000);
        awaitStatus("UNKNOWN");
        due();
        Payout first = store.claim(shopId, UUID.fromString(column("id")), Duration.ofMinutes(5))
                .orElseThrow();

        // Tant que la réservation court, personne d'autre ne s'en occupe.
        job.processDue();
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));

        jdbc.update("update payments.payouts set locked_until = now() - interval '1 second' where shop_id = ?", shopId);
        accept("success");
        job.processDue();

        assertThat(column("status")).isEqualTo("PAID_OUT");
        first.status = PayoutStatus.PENDING;
        assertThatThrownBy(() -> store.save(first)).hasMessageContaining("repris par un autre traitement");
        assertThat(column("status")).isEqualTo("PAID_OUT");
        var sent = JEKO.findAll(postRequestedFor(urlEqualTo(TRANSFERS)));
        assertThat(sent).hasSize(2);
        assertThat(sent.get(1).getBodyAsString()).isEqualTo(sent.get(0).getBodyAsString());
        assertThat(count("payments.payout_attempts")).isEqualTo(1);
    }

    @Test
    void theOwnerRestartsABlockedPayout() throws Exception {
        JEKO.stubFor(post(TRANSFERS).willReturn(error(400, "cash_out_compliance_level_required")));
        publish(10_000);
        awaitStatus("BLOCKED");

        assertThat(column("blocked_reason")).isEqualTo("COMPLIANCE_REQUIRED");
        JsonNode blocked = published("payments.payout.blocked");
        assertThat(blocked.get("reason").asString()).isEqualTo("COMPLIANCE_REQUIRED");
        assertFollowsSchema(blocked, "payments.payout.blocked.v1.json");
        String first = attempt("reference");
        String path = "/shops/" + shopId + "/payouts";
        String retry = path + "/" + column("id") + "/retry";

        UUID account = UUID.randomUUID();
        assertThat(call("POST", retry, issuer.staff(account, shopId)).statusCode())
                .isEqualTo(403);
        assertThat(call("POST", retry, issuer.owner(account, UUID.randomUUID())).statusCode())
                .isEqualTo(403);
        assertThat(call("GET", path, issuer.staff(account, shopId)).statusCode())
                .isEqualTo(403);
        // Le propriétaire d'une autre boutique, chez lui : rien à lire, rien à relancer.
        UUID otherShop = UUID.randomUUID();
        String intruder = issuer.owner(UUID.randomUUID(), otherShop);
        String otherPath = "/shops/" + otherShop + "/payouts";
        assertThat(call("GET", otherPath, intruder).body()).isEqualTo("[]");
        assertThat(call("POST", otherPath + "/" + column("id") + "/retry", intruder)
                        .statusCode())
                .isEqualTo(404);
        String owner = issuer.owner(account, shopId);
        var list = call("GET", path, owner);
        assertThat(list.body())
                .contains("\"blockedReason\":\"COMPLIANCE_REQUIRED\"")
                .doesNotContain("contact-1");
        assertThat(call("POST", path + "/" + UUID.randomUUID() + "/retry", owner)
                        .statusCode())
                .isEqualTo(404);

        accept("success");
        assertThat(call("POST", retry, owner).statusCode()).isEqualTo(200);
        var again = call("POST", retry, owner);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(again.body()).contains("payout.not-retryable");
        job.processDue();

        assertThat(column("status")).isEqualTo("PAID_OUT");
        assertThat(attempt("reference")).isNotEqualTo(first);
        assertThat(count("payments.payout_attempts")).isEqualTo(2);
        assertThat(jdbc.queryForList(
                        "select type from payments.payment_events where shop_id = ? order by position",
                        String.class,
                        shopId))
                .containsExactly(
                        "PAYOUT_PENDING",
                        "PAYOUT_SUBMITTING",
                        "PAYOUT_BLOCKED",
                        "PAYOUT_PENDING",
                        "PAYOUT_SUBMITTING",
                        "PAYOUT_PAID_OUT");
    }

    @Test
    void aConfirmedFailureIsRetriedLaterWithANewReferenceThenBlocked() {
        accept("error");
        publish(10_000);
        await(() -> jdbc.queryForObject(
                        "select count(*) from payments.payouts where shop_id = ? and status = 'PENDING'"
                                + " and attempt_count = 1 and locked_until is null",
                        Integer.class,
                        shopId)
                == 1);
        String first = attempt("reference");

        // Pas avant le délai prévu.
        job.processDue();
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));

        for (int retry = 0; retry < 5; retry++) {
            due();
            job.processDue();
        }

        assertThat(column("status")).isEqualTo("BLOCKED");
        assertThat(column("blocked_reason")).isEqualTo("FAILED_TOO_OFTEN");
        assertThat(jdbc.queryForObject(
                        "select count(distinct reference) from payments.payout_attempts where shop_id = ?",
                        Integer.class,
                        shopId))
                .isEqualTo(6);
        assertThat(attempt("reference")).isNotEqualTo(first);
    }

    @Test
    void anAcceptedTransferIsReadUntilDone() {
        accept("pending");
        publish(10_000);
        awaitStatus("SUBMITTED");
        String reference = attempt("reference");
        read(reference, "pending");

        // Un webhook annonce la fin, la lecture ne la confirme pas encore : à reprendre.
        assertThat(payouts.notified(shopId, reference, "wth-1")).isFalse();
        due();
        job.processDue();
        assertThat(column("status")).isEqualTo("SUBMITTED");

        read(reference, "success");
        var webhook = Map.of("transactionDetails", Map.of("id", "wth-1", "reference", reference));
        assertThat(webhooks.handle(shopId, json.valueToTree(webhook))).isTrue();

        assertThat(column("status")).isEqualTo("PAID_OUT");
        assertThat(column("provider_fee_amount")).isEqualTo("150");
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void anAttemptInterruptedByACrashIsSentAgainWithItsReference() {
        jdbc.update("""
                insert into payments.payouts (shop_id, id, payment_id, order_id, order_number, amount, currency,
                    status, attempt_count, next_attempt_at, locked_until)
                values (?, ?, ?, ?, 'CA-0001', 10000, 'XOF', 'SUBMITTING', 1, now(), now() - interval '1 second')
                """, shopId, UUID.randomUUID(), paymentId, orderId);
        jdbc.update("""
                insert into payments.payout_attempts (shop_id, payout_id, number, reference, contact_id, amount,
                    status, maybe_sent)
                select shop_id, id, 1, ?, 'contact-1', 10000, 'OPEN', true from payments.payouts where shop_id = ?
                """, "V" + shopId, shopId);
        accept("success");

        job.processDue();

        assertThat(column("status")).isEqualTo("PAID_OUT");
        JEKO.verify(postRequestedFor(urlEqualTo(TRANSFERS))
                .withRequestBody(matchingJsonPath("$.reference", equalTo("V" + shopId))));
        assertThatThrownBy(() -> jdbc.update("""
                        insert into payments.payout_attempts (shop_id, payout_id, number, reference, contact_id,
                            amount, status)
                        select shop_id, id, 2, 'V-autre', 'contact-1', 10000, 'OPEN'
                        from payments.payouts where shop_id = ?""", shopId)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void nothingIsSentAgainOnceTheContactHasChanged() {
        JEKO.stubFor(post(TRANSFERS).willReturn(aResponse().withStatus(500)));
        nothingFound();
        publish(10_000);
        awaitStatus("UNKNOWN");
        jdbc.update("update payments.merchant_accounts set payout_contact_id = 'contact-2' where shop_id = ?", shopId);

        due();
        job.processDue();

        assertThat(column("status")).isEqualTo("UNKNOWN");
        assertThat(count("payments.payout_attempts")).isEqualTo(1);
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void aRecentNumberChangeHoldsThePayout() {
        jdbc.update(
                "update payments.merchant_accounts set payouts_hold_until = now() + interval '1 day' where shop_id = ?",
                shopId);
        publish(10_000);
        awaitStatus("HOLD");
        JEKO.verify(0, postRequestedFor(urlEqualTo(TRANSFERS)));

        jdbc.update("""
                update payments.merchant_accounts set payouts_hold_until = now() - interval '1 second',
                    payout_contact_id = 'contact-2' where shop_id = ?""", shopId);
        accept("success");
        due();
        job.processDue();

        assertThat(column("status")).isEqualTo("PAID_OUT");
        JEKO.verify(postRequestedFor(urlEqualTo(TRANSFERS))
                .withRequestBody(matchingJsonPath("$.contactId", equalTo("contact-2"))));
    }

    @Test
    void aRiskHoldKeepsThePayoutWaitingUntilAnAdminReleasesIt() throws Exception {
        jdbc.update(
                "update payments.merchant_accounts set risk_hold_until = now() + interval '2 days' where shop_id = ?",
                shopId);
        publish(10_000);
        awaitStatus("HOLD");
        assertThat(count("payments.payout_attempts")).isZero();
        JEKO.verify(0, postRequestedFor(urlEqualTo(TRANSFERS)));
        due();
        job.processDue();
        assertThat(column("status")).isEqualTo("HOLD");
        JEKO.verify(0, postRequestedFor(urlEqualTo(TRANSFERS)));

        UUID caseId = UUID.randomUUID();
        jdbc.update("""
                insert into payments.risk_cases (shop_id, id, subject_type, subject_id, score, level, shadow)
                values (?, ?, 'ORDER', ?, 85, 'REVIEW', false)
                """, shopId, caseId, orderId);
        String admin = issuer.platform(UUID.randomUUID(), "ADMIN", true, Instant.now());
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/admin/risk/cases/" + caseId + "/decision"))
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"decision\":\"RELEASE_HOLD\",\"reason\":\"Commerçant joint par téléphone\"}"))
                .header("Authorization", "Bearer " + admin)
                .header("Content-Type", "application/json")
                .build();
        assertThat(http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode())
                .isEqualTo(200);

        accept("success");
        job.processDue();

        assertThat(column("status")).isEqualTo("PAID_OUT");
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void aSuspendedAccountBlocksAndACancelledOrderIsNotPaidOut() {
        jdbc.update("update payments.merchant_accounts set status = 'SUSPENDED' where shop_id = ?", shopId);
        publish(10_000);
        awaitStatus("BLOCKED");
        assertThat(column("blocked_reason")).isEqualTo("ACCOUNT_NOT_READY");

        jdbc.update("insert into payments.cancelled_orders (shop_id, order_id) values (?, ?)", shopId, orderId);
        payouts.retry(shopId, UUID.fromString(column("id")));
        job.processDue();

        assertThat(column("status")).isEqualTo("CANCELLED");
        assertThat(count("payments.payout_attempts")).isZero();
    }

    private void payment(String status) {
        jdbc.update("""
                insert into payments.payments (shop_id, id, order_id, order_number, attempt, method, currency,
                    merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host,
                    reference, status, deadline_at, expires_at)
                values (?, ?, ?, 'CA-0001', 1, 'WAVE', 'XOF', 10000, 411, 10411, 250, 150, 'chez-awa.butiki.ci',
                    ?, ?, now(), now())
                """, shopId, paymentId, orderId, "P" + paymentId, status);
    }

    private static ResponseDefinitionBuilder transfer(String status) {
        return okJson("""
                {"id":"wth-1","status":"%s","amount":{"amount":1000000,"currency":"XOF"},
                 "fees":{"amount":15000,"currency":"XOF"}}""".formatted(status));
    }

    private static ResponseDefinitionBuilder error(int status, String id) {
        return aResponse()
                .withStatus(status)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"id\":\"" + id + "\"}");
    }

    private static void accept(String status) {
        JEKO.stubFor(post(TRANSFERS).willReturn(transfer(status)));
    }

    private static void read(String reference, String status) {
        JEKO.stubFor(get(TRANSFERS + "/wth-1").willReturn(okJson("""
                {"id":"wth-1","reference":"%s","status":"%s","amount":{"amount":1000000,"currency":"XOF"},
                 "fees":{"amount":15000,"currency":"XOF"}}""".formatted(reference, status))));
    }

    private static void found(String reference, String status) {
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(okJson("""
                {"total":1,"perPage":100,"data":[{"id":"txn-1","type":"transfer","status":"%s","reference":"%s",
                 "amount":{"amount":1000000,"currency":"XOF"},"fees":{"amount":15000,"currency":"XOF"}}]}""".formatted(status, reference))));
    }

    /** Le premier envoi reste sans réponse, les suivants sont refusés, et rien n'apparaît chez Jèko. */
    private static void failThenRefuse(String errorId) {
        JEKO.stubFor(post(TRANSFERS)
                .inScenario("refus")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(500))
                .willSetStateTo("recue"));
        JEKO.stubFor(
                post(TRANSFERS).inScenario("refus").whenScenarioStateIs("recue").willReturn(error(400, errorId)));
        nothingFound();
    }

    private void longAgo() {
        jdbc.update(
                "update payments.payout_attempts set created_at = now() - interval '1 hour' where shop_id = ?", shopId);
    }

    private static void nothingFound() {
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(okJson("{\"total\":0,\"perPage\":100,\"data\":[]}")));
    }

    private String publish(long amount) {
        String event = json.writeValueAsString(Map.of(
                "id",
                UUID.randomUUID().toString(),
                "type",
                OrderPaidMessaging.KEY,
                "version",
                1,
                "occurredAt",
                Instant.now().toString(),
                "shopId",
                shopId.toString(),
                "correlationId",
                "test",
                "data",
                Map.of(
                        "orderId",
                        orderId.toString(),
                        "orderNumber",
                        "CA-0001",
                        "totalAmount",
                        amount,
                        "currency",
                        "XOF")));
        send(event);
        return event;
    }

    private void send(String event) {
        rabbit.convertAndSend("butiki.commerce", OrderPaidMessaging.KEY, event);
    }

    private void due() {
        jdbc.update("update payments.payouts set next_attempt_at = now() where shop_id = ?", shopId);
    }

    private void awaitStatus(String status) {
        await(() -> jdbc.queryForObject(
                        "select count(*) from payments.payouts where shop_id = ? and status = ?"
                                + " and locked_until is null",
                        Integer.class,
                        shopId,
                        status)
                == 1);
    }

    private static void await(BooleanSupplier condition) {
        long end = System.nanoTime() + 60_000_000_000L;
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("délai dépassé").isLessThan(end);
            Thread.onSpinWait();
        }
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table + " where shop_id = ?", Integer.class, shopId);
    }

    private String column(String name) {
        return jdbc.queryForObject(
                "select " + name + "::text from payments.payouts where shop_id = ?", String.class, shopId);
    }

    /** Valeur de la colonne pour le dernier essai. */
    private String attempt(String name) {
        return jdbc.queryForObject(
                "select " + name
                        + "::text from payments.payout_attempts where shop_id = ? order by number desc limit 1",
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

    private void assertFollowsSchema(JsonNode data, String file) {
        try {
            JsonNode schema = json.readTree(Files.readString(Path.of("..", "..", "contracts", "events", file)));
            assertThat(data.propertyNames())
                    .containsExactlyInAnyOrderElementsOf(
                            schema.get("properties").propertyNames());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private HttpResponse<String> call(String method, String path, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .header("Authorization", "Bearer " + token)
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
