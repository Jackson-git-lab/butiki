package ci.butiki.payments.account;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.payments.TestTokens;
import ci.butiki.payments.TestcontainersConfiguration;
import ci.butiki.payments.secrets.SecretCipher;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

/** De la boutique fermée aux clés effacées, contre un faux Jèko, avec PostgreSQL et RabbitMQ réels. */
@SpringBootTest(
        properties = {
            "butiki.payments.consumers.enabled=true",
            "butiki.payments.jeko.simulator=true",
            "butiki.payments.jeko.api-key-id=id-societe",
            "butiki.payments.jeko.api-key=cle-societe",
            "butiki.payments.jeko.max-attempts=1",
            "butiki.payments.jeko.requests-per-minute=100000",
            "butiki.payments.jeko.requests-per-five-minutes=100000",
            // La tâche planifiée est déclenchée à la main par le test.
            "butiki.payments.closure.poll-delay=1h"
        })
@Import({TestcontainersConfiguration.class, TestTokens.class})
// Son consommateur ne doit pas prendre les messages des autres tests.
@DirtiesContext
class AccountClosureTest {

    private static final String SUBSCRIPTIONS = "/partner_api/service_providers/business_webhook_subscriptions";

    @RegisterExtension
    static final WireMockExtension JEKO = WireMockExtension.newInstance().build();

    @DynamicPropertySource
    static void jeko(DynamicPropertyRegistry registry) {
        registry.add("butiki.payments.jeko.base-url", JEKO::baseUrl);
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SecretCipher cipher;

    @Autowired
    RabbitTemplate rabbit;

    @Autowired
    AccountClosureJob job;

    @Autowired
    AccountClosureStore closures;

    @Autowired
    MerchantKeys keys;

    private final JsonMapper json = JsonMapper.builder().build();

    private UUID shopId;
    private UUID orderId;
    private UUID paymentId;

    @BeforeEach
    void readyAccount() {
        jdbc.update("delete from payments.account_closures");
        shopId = UUID.randomUUID();
        orderId = UUID.randomUUID();
        paymentId = UUID.randomUUID();
        var keyId = cipher.encrypt("id-marchand", shopId, "api_key_id_enc");
        var key = cipher.encrypt("valeur-marchande", shopId, "api_key_enc");
        var signature = cipher.encrypt("signature", shopId, "webhook_secret_enc");
        jdbc.update(
                """
                insert into payments.merchant_accounts (shop_id, country, business_name, status, provider_business_id,
                    provider_store_id, api_key_id_enc, api_key_enc, webhook_secret_enc, secret_key_version,
                    payout_contact_id, payout_number_enc, payout_number_hash, payout_number_masked)
                values (?, 'CI', 'Chez Awa', 'READY', ?, ?, ?, ?, ?, ?, 'contact-1', ?, 'empreinte', '+225********04')
                """,
                shopId,
                "biz-" + shopId,
                "magasin-" + shopId,
                keyId.data(),
                key.data(),
                signature.data(),
                key.keyVersion(),
                new byte[] {1});
        jdbc.update("""
                insert into payments.payout_number_changes (shop_id, id, new_number_enc, secret_key_version,
                    new_number_hash, new_number_masked, status, actor_account_id)
                values (?, ?, ?, 1, 'nouvelle', '+225********05', 'AWAITING_CODE', ?)
                """, shopId, UUID.randomUUID(), new byte[] {2}, UUID.randomUUID());
        JEKO.stubFor(get(urlPathEqualTo(SUBSCRIPTIONS)).willReturn(okJson("[{\"id\":\"abo-1\"}]")));
        JEKO.stubFor(delete(urlPathEqualTo(SUBSCRIPTIONS + "/abo-1")).willReturn(okJson("{}")));
    }

    @Test
    void nothingIsErasedWhileAPayoutIsInProgress() {
        payment("SUCCEEDED");
        UUID payout = payout("SUBMITTED");
        close(UUID.randomUUID());

        job.processDue();

        assertNothingErased();
        assertThat(keys.closing(shopId)).isTrue();
        assertThat(keys.find(shopId)).get().matches(MerchantKeys.Merchant::ready);
        JEKO.verify(0, getRequestedFor(urlPathEqualTo(SUBSCRIPTIONS)));

        jdbc.update("update payments.payouts set status = 'PAID_OUT' where id = ?", payout);
        due();
        job.processDue();

        assertClosed();
    }

    @Test
    void theAccountIsErasedOnceTheMoneyIsSettled() {
        close(UUID.randomUUID());

        job.processDue();

        assertClosed();
        assertThat(keys.find(shopId)).isEmpty();
        assertThat(keys.webhookSecret(shopId)).isEmpty();
        JEKO.verify(1, deleteRequestedFor(urlPathEqualTo(SUBSCRIPTIONS + "/abo-1")));
        assertThat(events("payments.account.changed")).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "select status || ':' || (new_number_enc is null) from payments.payout_number_changes"
                                + " where shop_id = ?",
                        String.class,
                        shopId))
                .isEqualTo("CANCELLED:true");
        var published = json.readTree(jdbc.queryForObject(
                "select payload::text from payments.outbox_events where shop_id = ? and type = 'payments.account.closed'",
                String.class,
                shopId));
        assertThat(published.propertyNames()).containsExactlyElementsOf(schemaProperties());
    }

    @Test
    void theClosureResumesAfterJekoFails() {
        JEKO.stubFor(delete(urlPathEqualTo(SUBSCRIPTIONS + "/abo-1"))
                .willReturn(aResponse().withStatus(500)));
        close(UUID.randomUUID());

        job.processDue();

        assertNothingErased();
        // Pas de nouvel essai avant le délai.
        job.processDue();
        JEKO.verify(1, deleteRequestedFor(urlPathEqualTo(SUBSCRIPTIONS + "/abo-1")));

        JEKO.stubFor(delete(urlPathEqualTo(SUBSCRIPTIONS + "/abo-1")).willReturn(okJson("{}")));
        due();
        job.processDue();

        assertClosed();
    }

    @Test
    void aSecondDeliveryChangesNothingAndANewRequestOnlyConfirmsAgain() {
        UUID event = UUID.randomUUID();
        close(event);
        job.processDue();
        assertClosed();

        send(event);
        send(UUID.randomUUID());
        await(() -> events("payments.account.closed") == 2);
        job.processDue();

        assertThat(events("payments.account.closed")).isEqualTo(2);
        assertThat(events("payments.account.changed")).isEqualTo(1);
        JEKO.verify(1, deleteRequestedFor(urlPathEqualTo(SUBSCRIPTIONS + "/abo-1")));
        assertThat(jdbc.queryForObject(
                        "select count(*) from payments.merchant_account_changes where shop_id = ?",
                        Integer.class,
                        shopId))
                .isEqualTo(1);
    }

    @Test
    void aShopWithoutAccountIsConfirmed() {
        shopId = UUID.randomUUID();
        close(UUID.randomUUID());

        job.processDue();

        assertThat(events("payments.account.closed")).isEqualTo(1);
        JEKO.verify(0, getRequestedFor(urlPathEqualTo(SUBSCRIPTIONS)));
    }

    @Test
    void moneyNotSettledHoldsTheClosure() {
        payment("REQUESTED");
        assertThat(closures.pending(shopId).openPayment()).isTrue();

        // Encaissé, pas encore de reversement : Commerce ne l'a pas encore confirmé.
        status("payments", "SUCCEEDED");
        assertThat(closures.pending(shopId).unsettledPayment()).isTrue();

        status("payments", "AMOUNT_MISMATCH");
        assertThat(closures.pending(shopId).unsettledPayment()).isTrue();

        status("payments", "SUCCEEDED");
        UUID payout = payout("CANCELLED");
        assertThat(closures.pending(shopId).unsettledPayment()).isTrue();

        refund("BLOCKED", "INSUFFICIENT_BALANCE");
        assertThat(closures.pending(shopId).refund()).isTrue();

        // Sans numéro du payeur, l'argent reste dans le magasin tant que rien n'est déclaré ou reversé.
        refundReason("PAYER_NUMBER_UNAVAILABLE");
        assertThat(closures.pending(shopId).refund()).isTrue();

        // Reversement annulé après coup : l'argent est resté dans le magasin.
        refundReason("PAYOUT_ALREADY_SENT");
        assertThat(closures.pending(shopId).refund()).isTrue();
        assertThat(closures.pending(shopId).unsettledPayment()).isTrue();

        jdbc.update("update payments.payouts set status = 'PAID_OUT' where id = ?", payout);
        assertThat(closures.pending(shopId).none()).isTrue();

        jdbc.update(
                "update payments.payouts set status = 'BLOCKED', blocked_reason = 'REVIEW_REQUIRED' where id = ?",
                payout);
        assertThat(closures.pending(shopId).payout()).isTrue();
    }

    @Test
    void theFingerprintIsKeptThreeYears() {
        close(UUID.randomUUID());
        job.processDue();

        closedSince("3 years' - interval '1 day");
        job.purge();
        assertThat(column("payout_number_hash")).isEqualTo("empreinte");

        closedSince("3 years' + interval '1 day");
        job.purge();

        assertThat(column("payout_number_hash")).isNull();
        assertThat(column("payout_number_masked")).isNull();
        assertThat(jdbc.queryForObject(
                        "select new_number_hash from payments.payout_number_changes where shop_id = ?",
                        String.class,
                        shopId))
                .isNull();
    }

    /** La version précédente du service écrit encore pendant le déploiement : ses lignes restent acceptées. */
    @Test
    void onlyAClosedAccountMayLoseItsNumberAndItCannotKeepItsKeys() {
        assertThatThrownBy(() -> jdbc.update(
                        "update payments.merchant_accounts set payout_number_enc = null where shop_id = ?", shopId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                        "update payments.merchant_accounts set status = 'CLOSED', closed_at = now() where shop_id = ?",
                        shopId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void closedSince(String interval) {
        jdbc.update(
                "update payments.merchant_accounts set closed_at = now() - (interval '" + interval
                        + "') where shop_id = ?",
                shopId);
    }

    private void close(UUID eventId) {
        send(eventId);
        await(() -> closures.requested(shopId));
    }

    private void send(UUID eventId) {
        rabbit.convertAndSend(
                "butiki.commerce",
                "commerce.shop.closed",
                json.writeValueAsString(Map.of(
                        "id",
                        eventId.toString(),
                        "type",
                        "commerce.shop.closed",
                        "version",
                        1,
                        "shopId",
                        shopId.toString(),
                        "data",
                        Map.of(
                                "closedAt",
                                Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()))));
    }

    private void due() {
        jdbc.update("update payments.account_closures set next_attempt_at = now() where shop_id = ?", shopId);
    }

    private void assertNothingErased() {
        assertThat(column("status")).isEqualTo("READY");
        assertThat(column("api_key_enc")).isNotNull();
        assertThat(column("webhook_secret_enc")).isNotNull();
        assertThat(column("payout_number_enc")).isNotNull();
        assertThat(events("payments.account.closed")).isZero();
    }

    private void assertClosed() {
        assertThat(column("status")).isEqualTo("CLOSED");
        assertThat(column("closed_at")).isNotNull();
        assertThat(column("api_key_id_enc")).isNull();
        assertThat(column("api_key_enc")).isNull();
        assertThat(column("webhook_secret_enc")).isNull();
        assertThat(column("payout_number_enc")).isNull();
        assertThat(column("payout_number_hash")).isEqualTo("empreinte");
        assertThat(events("payments.account.closed")).isEqualTo(1);
    }

    private String column(String name) {
        return jdbc.queryForObject(
                "select " + name + "::text from payments.merchant_accounts where shop_id = ?", String.class, shopId);
    }

    private int events(String type) {
        return jdbc.queryForObject(
                "select count(*) from payments.outbox_events where shop_id = ? and type = ?",
                Integer.class,
                shopId,
                type);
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

    private void status(String table, String status) {
        jdbc.update("update payments." + table + " set status = ? where shop_id = ?", status, shopId);
    }

    private UUID payout(String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into payments.payouts (shop_id, id, payment_id, order_id, order_number, amount, currency, status)
                values (?, ?, ?, ?, 'CA-0001', 10000, 'XOF', ?)
                """, shopId, id, paymentId, orderId, status);
        return id;
    }

    private void refund(String status, String reason) {
        jdbc.update("""
                insert into payments.refunds (shop_id, id, payment_id, order_id, order_number, amount, currency, mode,
                    cause, status, blocked_reason)
                values (?, ?, ?, ?, 'CA-0001', 10000, 'XOF', 'TRANSFER_FROM_STORE', 'ORDER_REFUNDED', ?, ?)
                """, shopId, UUID.randomUUID(), paymentId, orderId, status, reason);
    }

    private void refundReason(String reason) {
        jdbc.update("update payments.refunds set blocked_reason = ? where shop_id = ?", reason, shopId);
    }

    private static List<String> schemaProperties() {
        try {
            var schema = JsonMapper.builder()
                    .build()
                    .readTree(Files.readString(
                            Path.of("..", "..", "contracts", "events", "payments.account.closed.v1.json")));
            return List.copyOf(schema.get("properties").propertyNames());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void await(BooleanSupplier condition) {
        long end = System.nanoTime() + 60_000_000_000L;
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("délai dépassé").isLessThan(end);
            Thread.onSpinWait();
        }
    }
}
