package ci.butiki.payments.refund;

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

import ci.butiki.payments.TestTokens;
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
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

/**
 * Du remboursement demandé au transfert vers le payeur, contre un faux Jèko, avec PostgreSQL et RabbitMQ réels. Les
 * règles d'argent : un seul remboursement par paiement, le prix payé au plus, le numéro du payeur seulement, jamais
 * après un reversement parti.
 */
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
class RefundFlowTest {

    private static final String TRANSFERS = "/partner_api/transfers";
    private static final String CONTACTS = "/partner_api/contacts";
    private static final String TRANSACTIONS = "/partner_api/transactions";
    private static final String PAYER = "+2250700000099";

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
    RefundJob job;

    @Autowired
    TestTokens.Issuer issuer;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private UUID shopId;
    private UUID orderId;
    private UUID paymentId;

    @BeforeEach
    void paidOrder() {
        // Les files de traitement sont communes : les lignes des autres tests ne doivent plus être relues.
        jdbc.update("update payments.refunds set next_attempt_at = null");
        jdbc.update("update payments.payouts set next_attempt_at = null");
        JEKO.resetAll();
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
        jdbc.update("""
                insert into payments.payments (shop_id, id, order_id, order_number, attempt, method, currency,
                    merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host,
                    reference, status, deadline_at, expires_at)
                values (?, ?, ?, 'CA-0001', 1, 'WAVE', 'XOF', 10000, 411, 10411, 250, 150, 'chez-awa.butiki.ci',
                    ?, 'SUCCEEDED', now(), now())
                """, shopId, paymentId, orderId, "P" + paymentId);
        var number = cipher.encrypt(PAYER, shopId, "payer_number_enc");
        jdbc.update(
                "update payments.payments set payer_number_enc = ?, secret_key_version = ? where shop_id = ?",
                number.data(),
                number.keyVersion(),
                shopId);
        JEKO.stubFor(post(CONTACTS).willReturn(okJson("{\"id\":\"contact-payeur\"}")));
    }

    @Test
    void beforeThePayoutTheBuyerGetsThePriceOnceAndThePayoutIsCancelled() {
        payout("PENDING", null);
        accept("success");
        String event = publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        awaitRefund("COMPLETED");

        assertThat(payoutColumn("status")).isEqualTo("CANCELLED");
        // Le numéro du payeur seulement, le prix payé seulement.
        JEKO.verify(
                1,
                postRequestedFor(urlEqualTo(CONTACTS))
                        .withRequestBody(matchingJsonPath("$.identifier.number", equalTo(PAYER))));
        JEKO.verify(
                1,
                postRequestedFor(urlEqualTo(TRANSFERS))
                        .withHeader("X-API-KEY", equalTo("valeur-marchande"))
                        .withRequestBody(matchingJsonPath("$.contactId", equalTo("contact-payeur")))
                        .withRequestBody(matchingJsonPath("$.storeId", equalTo("magasin-" + shopId)))
                        .withRequestBody(matchingJsonPath("$.amountCents", equalTo("1000000")))
                        .withRequestBody(matchingJsonPath("$.reference", equalTo(refund("reference")))));
        assertThat(refund("reference")).matches("R[0-9a-f]{32}-1");
        assertThat(refund("amount")).isEqualTo("10000");

        // Le même événement, puis le même fait sous un autre identifiant, puis la commande annoncée payée : rien de
        // plus.
        send(event);
        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        publishPaid(10_000);
        settle(OrderRefundedMessaging.REFUNDED_QUEUE, "payments.order-paid");
        job.processDue();

        assertThat(count("payments.refunds")).isEqualTo(1);
        assertThat(count("payments.payouts")).isEqualTo(1);
        assertThat(payoutColumn("status")).isEqualTo("CANCELLED");
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void aBlockedPayoutIsCancelledToo() {
        payout("BLOCKED", "COMPLIANCE_REQUIRED");
        accept("success");

        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        awaitRefund("COMPLETED");

        assertThat(payoutColumn("status")).isEqualTo("CANCELLED");
        assertThat(payoutColumn("blocked_reason")).isNull();
    }

    @ParameterizedTest
    @CsvSource({
        "SUBMITTING,",
        "SUBMITTED,",
        "UNKNOWN,",
        "PAID_OUT,",
        "BLOCKED,REVIEW_REQUIRED",
    })
    void oncePayoutMayHaveLeftNothingIsRefundedFromTheStore(String status, String reason) {
        payout(status, reason);
        accept("success");

        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        awaitRefund("BLOCKED");

        assertThat(refund("blocked_reason")).isEqualTo("PAYOUT_ALREADY_SENT");
        assertThat(payoutColumn("status")).isEqualTo(status);
        assertThat(refund("reference")).isNull();
        JEKO.verify(0, postRequestedFor(urlEqualTo(CONTACTS)));
        JEKO.verify(0, postRequestedFor(urlEqualTo(TRANSFERS)));
        // Même bloqué, il compte : un second remboursement du même paiement est impossible.
        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        settle(OrderRefundedMessaging.REFUNDED_QUEUE, "payments.order-paid");
        assertThat(count("payments.refunds")).isEqualTo(1);
    }

    @Test
    void withoutThePayerNumberNothingIsRefundedAndThePayoutStays() {
        payout("PENDING", null);
        jdbc.update("update payments.payments set payer_number_enc = null where shop_id = ?", shopId);

        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        awaitRefund("BLOCKED");

        assertThat(refund("blocked_reason")).isEqualTo("PAYER_NUMBER_UNAVAILABLE");
        assertThat(payoutColumn("status")).isEqualTo("PENDING");
        JEKO.verify(0, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void aPriceDifferentFromThePaymentGoesToTheDeadLetterQueue() {
        payout("PENDING", null);

        publish(RefundMode.TRANSFER_FROM_STORE, 12_000);

        var dead = rabbit.receive(OrderRefundedMessaging.REFUNDED_QUEUE + ".dlq", 10_000);
        assertThat(dead).isNotNull();
        assertThat(new String(dead.getBody(), StandardCharsets.UTF_8)).contains(orderId.toString());
        assertThat(count("payments.refunds")).isZero();
        assertThat(payoutColumn("status")).isEqualTo("PENDING");
        JEKO.verify(0, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void aDeclaredRefundIsOnlyRecordedAndMovesNoMoney() {
        payout("PENDING", null);

        publishDeclared(4_000);
        awaitRefund("DECLARED");

        assertThat(refund("mode")).isEqualTo("DECLARED_BY_MERCHANT");
        assertThat(refund("amount")).isEqualTo("4000");
        assertThat(refund("declared_on")).isEqualTo("2026-12-09");
        assertThat(payoutColumn("status")).isEqualTo("PENDING");
        JEKO.verify(0, postRequestedFor(urlEqualTo(TRANSFERS)));
        // Une seconde déclaration du même paiement ne s'ajoute pas.
        publishDeclared(5_000);
        settle(OrderRefundedMessaging.REFUNDED_QUEUE, "payments.order-paid");
        assertThat(count("payments.refunds")).isEqualTo(1);
        assertThat(refund("amount")).isEqualTo("4000");
    }

    @Test
    void aDeclaredAmountAboveThePricePaidGoesToTheDeadLetterQueue() {
        publishDeclared(10_001);

        assertThat(rabbit.receive(OrderRefundedMessaging.REFUNDED_QUEUE + ".dlq", 10_000))
                .isNotNull();
        assertThat(count("payments.refunds")).isZero();
    }

    @Test
    void aDeclinedPaymentIsRefundedToThePayerForThePriceOnly() {
        accept("success");

        publishDeclined(10_000);
        awaitRefund("COMPLETED");

        assertThat(refund("cause")).isEqualTo("PAYMENT_DECLINED");
        JEKO.verify(
                1,
                postRequestedFor(urlEqualTo(TRANSFERS))
                        .withRequestBody(matchingJsonPath("$.amountCents", equalTo("1000000"))));
        // Les frais d'encaissement (411) ne sont pas rendus : le total payé n'est jamais le montant du transfert.
        JEKO.verify(
                0,
                postRequestedFor(urlEqualTo(TRANSFERS))
                        .withRequestBody(matchingJsonPath("$.amountCents", equalTo("1041100"))));
    }

    @Test
    void aDeclinedPaymentWithAnotherPriceGoesToTheDeadLetterQueue() {
        publishDeclined(12_000);

        assertThat(rabbit.receive(OrderRefundedMessaging.DECLINED_QUEUE + ".dlq", 10_000))
                .isNotNull();
        assertThat(count("payments.refunds")).isZero();
    }

    @Test
    void afterATimeoutTheSameTransferIsSentAgainWithTheSameReference() {
        payout("PENDING", null);
        JEKO.stubFor(post(TRANSFERS)
                .inScenario("delai")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(500))
                .willSetStateTo("recue"));
        JEKO.stubFor(post(TRANSFERS)
                .inScenario("delai")
                .whenScenarioStateIs("recue")
                .willReturn(error(409, "transfer_exists_with_reference")));
        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        awaitRefund("UNKNOWN");
        String reference = refund("reference");
        found(reference, "success");

        due();
        job.processDue();

        assertThat(refund("status")).isEqualTo("COMPLETED");
        assertThat(refund("reference")).isEqualTo(reference);
        var sent = JEKO.findAll(postRequestedFor(urlEqualTo(TRANSFERS)));
        assertThat(sent).hasSize(2);
        assertThat(sent.get(1).getBodyAsString()).isEqualTo(sent.get(0).getBodyAsString());
        // Un seul contact : le renvoi ne le refait pas.
        JEKO.verify(1, postRequestedFor(urlEqualTo(CONTACTS)));
    }

    @Test
    void theOwnerRestartsABlockedRefundWithANewReference() throws Exception {
        JEKO.stubFor(post(TRANSFERS).willReturn(error(400, "insufficient_balance")));
        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        awaitRefund("BLOCKED");
        assertThat(refund("blocked_reason")).isEqualTo("INSUFFICIENT_BALANCE");
        String path = "/shops/" + shopId + "/refunds";
        String retry = path + "/" + refund("id") + "/retry";

        UUID account = UUID.randomUUID();
        assertThat(call("POST", retry, issuer.staff(account, shopId)).statusCode())
                .isEqualTo(403);
        assertThat(call("POST", retry, issuer.owner(account, UUID.randomUUID())).statusCode())
                .isEqualTo(403);
        // Le propriétaire d'une autre boutique, chez lui : rien à lire, rien à relancer.
        UUID otherShop = UUID.randomUUID();
        String intruder = issuer.owner(UUID.randomUUID(), otherShop);
        String otherPath = "/shops/" + otherShop + "/refunds";
        assertThat(call("GET", otherPath, intruder).body()).isEqualTo("[]");
        assertThat(call("POST", otherPath + "/" + refund("id") + "/retry", intruder)
                        .statusCode())
                .isEqualTo(404);
        String owner = issuer.owner(account, shopId);
        var list = call("GET", path, owner);
        assertThat(list.body())
                .contains("\"blockedReason\":\"INSUFFICIENT_BALANCE\"")
                .doesNotContain("contact-payeur")
                .doesNotContain(PAYER);
        assertThat(call("POST", path + "/" + UUID.randomUUID() + "/retry", owner)
                        .statusCode())
                .isEqualTo(404);

        accept("success");
        assertThat(call("POST", retry, owner).statusCode()).isEqualTo(200);
        var again = call("POST", retry, owner);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(again.body()).contains("refund.not-retryable");
        job.processDue();

        assertThat(refund("status")).isEqualTo("COMPLETED");
        assertThat(refund("reference")).matches("R[0-9a-f]{32}-2");
        // Une seule fois l'argent a bougé : le premier ordre a été refusé.
        JEKO.verify(
                1,
                postRequestedFor(urlEqualTo(TRANSFERS))
                        .withRequestBody(matchingJsonPath("$.reference", equalTo(refund("reference")))));
    }

    @Test
    void aBlockedRefundForAnUncertainTransferCannotBeRestartedByTheOwner() throws Exception {
        jdbc.update("""
                insert into payments.refunds (shop_id, id, payment_id, order_id, order_number, amount, currency, mode,
                    cause, status, blocked_reason, reference, maybe_sent, attempt_count)
                values (?, ?, ?, ?, 'CA-0001', 10000, 'XOF', 'TRANSFER_FROM_STORE', 'ORDER_REFUNDED', 'BLOCKED',
                    'REVIEW_REQUIRED', 'R-incertain', true, 1)
                """, shopId, UUID.randomUUID(), paymentId, orderId);

        var retry = call(
                "POST",
                "/shops/" + shopId + "/refunds/" + refund("id") + "/retry",
                issuer.owner(UUID.randomUUID(), shopId));

        assertThat(retry.statusCode()).isEqualTo(409);
        assertThat(refund("status")).isEqualTo("BLOCKED");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void theDeclinedPaymentIsRefundedAndThePayoutGoesToTheRetainedOne(boolean declinedFirst) {
        UUID retained = secondPayment();
        accept("success");

        if (declinedFirst) {
            publishDeclined(10_000);
            awaitRefund("COMPLETED");
            publishPaid(10_000, retained);
        } else {
            publishPaid(10_000, retained);
            await(() -> count("payments.payouts") == 1);
            publishDeclined(10_000);
            awaitRefund("COMPLETED");
        }
        await(() -> count("payments.payouts") == 1);
        settle("payments.order-paid", OrderRefundedMessaging.DECLINED_QUEUE);

        assertThat(payoutColumn("payment_id")).isEqualTo(retained.toString());
        assertThat(payoutColumn("status")).isNotEqualTo("CANCELLED");
        assertThat(refund("payment_id")).isEqualTo(paymentId.toString());
    }

    @Test
    void aDeclinedPaymentThatCarriesThePayoutGoesToTheDeadLetterQueue() {
        payout("PENDING", null);

        publishDeclined(10_000);

        assertThat(rabbit.receive(OrderRefundedMessaging.DECLINED_QUEUE + ".dlq", 10_000))
                .isNotNull();
        assertThat(count("payments.refunds")).isZero();
        assertThat(payoutColumn("status")).isEqualTo("PENDING");
        JEKO.verify(0, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @ParameterizedTest
    @CsvSource({"PENDING,CANCELLED,COMPLETED", "PAID_OUT,PAID_OUT,BLOCKED"})
    void thePayoutOfAnotherPaymentOfTheOrderCountsForARefund(String before, String after, String refunded) {
        payout(before, null);
        paymentId = secondPayment();
        giveThePayerNumber();
        accept("success");

        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        awaitRefund(refunded);

        assertThat(payoutColumn("status")).isEqualTo(after);
    }

    @Test
    void aRefundThatTheStoreCannotPayDoesNotKeepTheMerchantFromBeingPaid() {
        jdbc.update("update payments.payments set payer_number_enc = null where shop_id = ?", shopId);
        accept("success");
        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        awaitRefund("BLOCKED");

        publishPaid(10_000, paymentId);

        await(() -> count("payments.payouts") == 1);
    }

    @Test
    void aBlockedTransferWithNothingSentBecomesADeclaration() {
        payout("PAID_OUT", null);
        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        awaitRefund("BLOCKED");

        publishDeclared(4_000);
        awaitRefund("DECLARED");

        assertThat(refund("mode")).isEqualTo("DECLARED_BY_MERCHANT");
        assertThat(refund("amount")).isEqualTo("4000");
        assertThat(refund("blocked_reason")).isNull();
        assertThat(jdbc.queryForObject(
                        "select count(*) from payments.payment_events where shop_id = ? and type = 'REFUND_DECLARED'",
                        Integer.class,
                        shopId))
                .isEqualTo(1);
    }

    @Test
    void declaringReopensThePayoutCancelledOnAnotherPaymentOfTheOrder() {
        payout("PENDING", null);
        paymentId = secondPayment();
        giveThePayerNumber();
        JEKO.stubFor(post(TRANSFERS).willReturn(error(400, "transfer_refused")));
        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        awaitRefund("BLOCKED");
        assertThat(payoutColumn("status")).isEqualTo("CANCELLED");

        publishDeclared(10_000);
        awaitRefund("DECLARED");

        assertThat(payoutColumn("status")).isNotEqualTo("CANCELLED");
    }

    @Test
    void aBlockedTransferThatMayHaveLeftIsNotDeclared() {
        uncertainRefund();

        publishDeclared(4_000);
        settle(OrderRefundedMessaging.REFUNDED_QUEUE);

        assertThat(refund("status")).isEqualTo("BLOCKED");
        assertThat(refund("mode")).isEqualTo("TRANSFER_FROM_STORE");
    }

    @Test
    void aTransferWithoutFeesCompletesTheRefund() {
        JEKO.stubFor(post(TRANSFERS).willReturn(okJson("""
                {"id":"wth-1","status":"success","amount":{"amount":1000000,"currency":"XOF"}}""")));

        publish(RefundMode.TRANSFER_FROM_STORE, 10_000);
        awaitRefund("COMPLETED");

        assertThat(refund("provider_fee_amount")).isNull();
    }

    private void uncertainRefund() {
        jdbc.update("""
                insert into payments.refunds (shop_id, id, payment_id, order_id, order_number, amount, currency, mode,
                    cause, status, blocked_reason, reference, maybe_sent, attempt_count)
                values (?, ?, ?, ?, 'CA-0001', 10000, 'XOF', 'TRANSFER_FROM_STORE', 'ORDER_REFUNDED', 'BLOCKED',
                    'REVIEW_REQUIRED', ?, true, 1)
                """, shopId, UUID.randomUUID(), paymentId, orderId, "R-" + shopId);
    }

    /** Un second essai réussi de la même commande. */
    private UUID secondPayment() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into payments.payments (shop_id, id, order_id, order_number, attempt, method, currency,
                    merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host,
                    reference, status, deadline_at, expires_at)
                values (?, ?, ?, 'CA-0001', 2, 'WAVE', 'XOF', 10000, 411, 10411, 250, 150, 'chez-awa.butiki.ci',
                    ?, 'SUCCEEDED', now(), now())
                """, shopId, id, orderId, "P" + id);
        return id;
    }

    private void giveThePayerNumber() {
        var number = cipher.encrypt(PAYER, shopId, "payer_number_enc");
        jdbc.update(
                "update payments.payments set payer_number_enc = ?, secret_key_version = ? where shop_id = ?",
                number.data(),
                number.keyVersion(),
                shopId);
    }

    private void payout(String status, String blockedReason) {
        jdbc.update("""
                insert into payments.payouts (shop_id, id, payment_id, order_id, order_number, amount, currency,
                    status, blocked_reason)
                values (?, ?, ?, ?, 'CA-0001', 10000, 'XOF', ?, ?)
                """, shopId, UUID.randomUUID(), paymentId, orderId, status, blockedReason);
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

    private static void found(String reference, String status) {
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(okJson("""
                {"total":1,"perPage":100,"data":[{"id":"txn-1","type":"transfer","status":"%s","reference":"%s",
                 "amount":{"amount":1000000,"currency":"XOF"},"fees":{"amount":15000,"currency":"XOF"}}]}""".formatted(status, reference))));
    }

    private String publish(RefundMode mode, long totalAmount) {
        String event = envelope(
                OrderRefundedMessaging.REFUNDED_KEY,
                Map.of(
                        "orderId",
                        orderId.toString(),
                        "orderNumber",
                        "CA-0001",
                        "mode",
                        mode.name(),
                        "totalAmount",
                        totalAmount,
                        "currency",
                        "XOF",
                        "paymentId",
                        paymentId.toString()));
        send(OrderRefundedMessaging.REFUNDED_KEY, event);
        return event;
    }

    private void publishDeclared(long amount) {
        send(
                OrderRefundedMessaging.REFUNDED_KEY,
                envelope(
                        OrderRefundedMessaging.REFUNDED_KEY,
                        Map.of(
                                "orderId",
                                orderId.toString(),
                                "orderNumber",
                                "CA-0001",
                                "mode",
                                RefundMode.DECLARED_BY_MERCHANT.name(),
                                "totalAmount",
                                10_000,
                                "currency",
                                "XOF",
                                "paymentId",
                                paymentId.toString(),
                                "amount",
                                amount,
                                "declaredOn",
                                "2026-12-09")));
    }

    private void publishDeclined(long amount) {
        send(
                OrderRefundedMessaging.DECLINED_KEY,
                envelope(
                        OrderRefundedMessaging.DECLINED_KEY,
                        Map.of(
                                "orderId",
                                orderId.toString(),
                                "orderNumber",
                                "CA-0001",
                                "paymentId",
                                paymentId.toString(),
                                "amount",
                                amount,
                                "currency",
                                "XOF",
                                "reason",
                                "STOCK_INSUFFICIENT")));
    }

    private void publishPaid(long amount) {
        send(
                "commerce.order.paid",
                envelope(
                        "commerce.order.paid",
                        Map.of(
                                "orderId",
                                orderId.toString(),
                                "orderNumber",
                                "CA-0001",
                                "totalAmount",
                                amount,
                                "currency",
                                "XOF")));
    }

    private void publishPaid(long amount, UUID retained) {
        send(
                "commerce.order.paid",
                envelope(
                        "commerce.order.paid",
                        Map.of(
                                "orderId",
                                orderId.toString(),
                                "orderNumber",
                                "CA-0001",
                                "totalAmount",
                                amount,
                                "currency",
                                "XOF",
                                "paymentId",
                                retained.toString())));
    }

    private String envelope(String type, Map<String, Object> data) {
        return json.writeValueAsString(Map.of(
                "id",
                UUID.randomUUID().toString(),
                "type",
                type,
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
    }

    private void send(String event) {
        send(OrderRefundedMessaging.REFUNDED_KEY, event);
    }

    private void send(String key, String event) {
        rabbit.convertAndSend("butiki.commerce", key, event);
    }

    private void due() {
        jdbc.update("update payments.refunds set next_attempt_at = now() where shop_id = ?", shopId);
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

    /** Attend que les files soient vides, puis laisse finir les messages en cours : rien d'autre ne doit arriver. */
    private void settle(String... queues) {
        for (String queue : queues) {
            await(() -> rabbit.execute(channel -> channel.messageCount(queue)) == 0);
        }
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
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

    private String refund(String column) {
        return jdbc.queryForObject(
                "select " + column + "::text from payments.refunds where shop_id = ?", String.class, shopId);
    }

    private String payoutColumn(String column) {
        return jdbc.queryForObject(
                "select " + column + "::text from payments.payouts where shop_id = ?", String.class, shopId);
    }

    private HttpResponse<String> call(String method, String path, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .header("Authorization", "Bearer " + token)
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
