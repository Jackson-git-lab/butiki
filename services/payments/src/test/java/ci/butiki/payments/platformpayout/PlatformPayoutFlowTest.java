package ci.butiki.payments.platformpayout;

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

import ci.butiki.payments.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Du virement quotidien des abonnements au Wave de Butiki, contre un faux Jèko et PostgreSQL réel. Les tâches planifiées
 * sont espacées : les tests appellent eux-mêmes la préparation et le traitement.
 */
@SpringBootTest(
        properties = {
            "butiki.payments.jeko.simulator=true",
            "butiki.payments.jeko.max-attempts=1",
            "butiki.payments.jeko.read-timeout=30s",
            "butiki.payments.platform.SN.currency=XOF",
            "butiki.payments.platform.SN.api-key-id=id-butiki-sn",
            "butiki.payments.platform.SN.api-key=cle-butiki-sn",
            "butiki.payments.platform.SN.store-id=magasin-butiki-sn",
            "butiki.payments.platform.SN.webhook-secret=secret-butiki-sn",
            "butiki.payments.platform.SN.payout-number=+221770000099",
            "butiki.payments.platform.SN.max-collection-rate-bps=150",
            "butiki.payments.platform.SN.max-payout-rate-bps=150",
            "butiki.payments.platform-payout.run-at=00:00",
            "butiki.payments.platform-payout.max-amount=15000",
            "butiki.payments.platform-payout.plan-delay=1h",
            "butiki.payments.platform-payout.poll-delay=1h"
        })
@Import(TestcontainersConfiguration.class)
@DirtiesContext
class PlatformPayoutFlowTest {

    private static final String TRANSFERS = "/partner_api/transfers";
    private static final String CONTACTS = "/partner_api/contacts";
    private static final String TRANSACTIONS = "/partner_api/transactions";

    @RegisterExtension
    static final WireMockExtension JEKO = WireMockExtension.newInstance().build();

    @DynamicPropertySource
    static void jeko(DynamicPropertyRegistry registry) {
        registry.add("butiki.payments.jeko.base-url", JEKO::baseUrl);
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformPayouts payouts;

    @BeforeEach
    void clean() {
        // La base est partagée entre les tests : on repart d'un pays vide.
        clearSweeps();
        jdbc.update("delete from payments.platform_accounts where country = 'SN'");
        JEKO.resetAll();
        JEKO.stubFor(post(CONTACTS).willReturn(okJson("{\"id\":\"contact-butiki\"}")));
    }

    private void clearSweeps() {
        jdbc.update("delete from payments.platform_payout_attempts where payout_id in"
                + " (select id from payments.platform_payouts where country = 'SN')");
        jdbc.update("delete from payments.platform_payout_items where payout_id in"
                + " (select id from payments.platform_payouts where country = 'SN')");
        jdbc.update("delete from payments.platform_payouts where country = 'SN'");
        jdbc.update("delete from payments.payments where platform_country = 'SN'");
    }

    @Test
    void theDaysMoneyIsSplitAndNeverSweptTwice() {
        for (int i = 0; i < 3; i++) {
            subscription(10_000);
        }

        payouts.planDue();

        assertThat(jdbc.queryForList(
                        "select chunk || ':' || amount from payments.platform_payouts where country = 'SN'"
                                + " order by chunk",
                        String.class))
                .containsExactly("1:10000", "2:10000", "3:10000");
        assertThat(count("platform_payout_items i join payments.platform_payouts p on p.id = i.payout_id"
                        + " where p.country = 'SN'"))
                .isEqualTo(3);

        // Plus rien à préparer pour ce jour, même si un paiement est arrivé depuis.
        subscription(10_000);
        payouts.planDue();
        assertThat(count("platform_payouts where country = 'SN'")).isEqualTo(3);

        // Un paiement n'est jamais rattaché à deux virements.
        assertThatThrownBy(() -> jdbc.update("""
                        insert into payments.platform_payout_items (payout_id, shop_id, payment_id, amount)
                        select (select id from payments.platform_payouts where country = 'SN' and chunk = 2),
                               shop_id, payment_id, amount
                        from payments.platform_payout_items i
                        where i.payout_id = (select id from payments.platform_payouts
                                             where country = 'SN' and chunk = 1)
                        """)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void twoInstancesPlanningTheSameDayCreateItOnce() throws Exception {
        subscription(10_000);
        subscription(4_000);
        var day = java.time.LocalDate.now();

        var pool = java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            var calls = new java.util.ArrayList<java.util.concurrent.Future<List<UUID>>>();
            for (int i = 0; i < 4; i++) {
                calls.add(pool.submit(() -> payouts.plan("SN", day)));
            }
            int created = 0;
            for (var call : calls) {
                created += call.get().size();
            }
            assertThat(created).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject(
                        "select sum(amount) from payments.platform_payouts where country = 'SN'", Long.class))
                .isEqualTo(14_000);
    }

    @Test
    void onlyThePricesOfSuccessfulSubscriptionsAreSwept() {
        subscription(10_000);
        UUID failed = subscription(10_000);
        jdbc.update("update payments.payments set status = 'FAILED' where id = ?", failed);
        UUID order = subscription(10_000);
        jdbc.update("update payments.payments set purpose = 'ORDER', platform_country = null where id = ?", order);

        payouts.planDue();

        assertThat(count("platform_payout_items i join payments.platform_payouts p on p.id = i.payout_id"
                        + " where p.country = 'SN'"))
                .isEqualTo(1);
    }

    @Test
    void theTransferGoesOnceToButikisContactWithItsOwnKey() {
        accept("success");
        subscription(10_000);
        payouts.planDue();

        assertThat(payouts.processDue()).isTrue();

        JEKO.verify(postRequestedFor(urlEqualTo(TRANSFERS))
                .withHeader("X-API-KEY", equalTo("cle-butiki-sn"))
                .withRequestBody(matchingJsonPath("$.contactId", equalTo("contact-butiki")))
                .withRequestBody(matchingJsonPath("$.storeId", equalTo("magasin-butiki-sn")))
                .withRequestBody(matchingJsonPath("$.amountCents", equalTo("1000000")))
                .withRequestBody(matchingJsonPath("$.reference", equalTo(reference()))));
        assertThat(reference()).matches("B[0-9a-f]{32}");
        assertThat(column("status")).isEqualTo("PAID_OUT");
        assertThat(column("provider_fee_amount")).isEqualTo("150");
        JEKO.verify(1, postRequestedFor(urlEqualTo(CONTACTS)));

        assertThat(payouts.processDue()).isFalse();
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void afterATimeoutTheSameRequestIsSentAgainAndAConflictFollowsTheExistingTransfer() {
        JEKO.stubFor(post(TRANSFERS)
                .inScenario("delai")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(500))
                .willSetStateTo("recue"));
        JEKO.stubFor(post(TRANSFERS)
                .inScenario("delai")
                .whenScenarioStateIs("recue")
                .willReturn(error(409, "transfer_exists_with_reference")));
        subscription(10_000);
        payouts.planDue();

        payouts.processDue();
        assertThat(column("status")).isEqualTo("UNKNOWN");
        String reference = reference();
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(okJson("""
                {"total":1,"perPage":100,"data":[{"id":"txn-1","type":"transfer","status":"success","reference":"%s",
                 "amount":{"amount":1000000,"currency":"XOF"},"fees":{"amount":15000,"currency":"XOF"}}]}""".formatted(reference))));
        due();
        payouts.processDue();

        assertThat(column("status")).isEqualTo("PAID_OUT");
        assertThat(count("platform_payout_attempts a join payments.platform_payouts p on p.id = a.payout_id"
                        + " where p.country = 'SN'"))
                .isEqualTo(1);
        var sent = JEKO.findAll(postRequestedFor(urlEqualTo(TRANSFERS)));
        assertThat(sent).hasSize(2);
        assertThat(sent.get(1).getBodyAsString()).isEqualTo(sent.get(0).getBodyAsString());
    }

    @Test
    void aDefinitiveRefusalBlocksTheTransferWithoutAnotherAttempt() {
        JEKO.stubFor(post(TRANSFERS).willReturn(error(400, "cash_out_compliance_level_required")));
        subscription(10_000);
        payouts.planDue();

        payouts.processDue();

        assertThat(column("status")).isEqualTo("BLOCKED");
        assertThat(column("blocked_reason")).isEqualTo("COMPLIANCE_REQUIRED");
        assertThat(column("next_attempt_at")).isNull();
        assertThat(payouts.processDue()).isFalse();
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    @Test
    void aChangedNumberHoldsTheTransfersThenCreatesTheNewContact() {
        accept("success");
        subscription(10_000);
        payouts.planDue();
        payouts.processDue();
        assertThat(column("status")).isEqualTo("PAID_OUT");

        // Le numéro configuré n'est plus celui du contact enregistré.
        jdbc.update("update payments.platform_accounts set payout_number_hash = 'ancien' where country = 'SN'");
        clearSweeps();
        subscription(4_000);
        payouts.planDue();
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));

        payouts.processDue();

        assertThat(column("status")).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject(
                        "select payouts_hold_until > now() + interval '23 hours' from payments.platform_accounts"
                                + " where country = 'SN'",
                        Boolean.class))
                .isTrue();
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));

        // La retenue est finie : le nouveau contact est créé, puis le virement part.
        JEKO.stubFor(post(CONTACTS).willReturn(okJson("{\"id\":\"contact-nouveau\"}")));
        jdbc.update("update payments.platform_accounts set payouts_hold_until = now() - interval '1 minute'"
                + " where country = 'SN'");
        due();
        payouts.processDue();

        assertThat(column("status")).isEqualTo("PAID_OUT");
        JEKO.verify(postRequestedFor(urlEqualTo(TRANSFERS))
                .withRequestBody(matchingJsonPath("$.contactId", equalTo("contact-nouveau"))));
    }

    @Test
    void aConfirmedErrorIsRetriedWithANewReference() {
        JEKO.stubFor(post(TRANSFERS).willReturn(okJson("""
                {"id":"wth-1","status":"error","amount":{"amount":1000000,"currency":"XOF"}}""")));
        subscription(10_000);
        payouts.planDue();
        payouts.processDue();
        assertThat(column("status")).isEqualTo("PENDING");
        String first = reference();

        JEKO.resetMappings();
        JEKO.stubFor(post(CONTACTS).willReturn(okJson("{\"id\":\"contact-butiki\"}")));
        accept("success");
        due();
        payouts.processDue();

        assertThat(column("status")).isEqualTo("PAID_OUT");
        assertThat(reference()).isNotEqualTo(first);
        assertThat(jdbc.queryForList(
                        "select a.status from payments.platform_payout_attempts a"
                                + " join payments.platform_payouts p on p.id = a.payout_id where p.country = 'SN'"
                                + " order by a.number",
                        String.class))
                .containsExactly("FAILED", "SUCCEEDED");
    }

    @Test
    void aChangedNumberNeverResendsAnOpenAttemptToTheOldContact() {
        JEKO.stubFor(post(TRANSFERS).willReturn(aResponse().withStatus(500)));
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(okJson("{\"total\":0,\"perPage\":100,\"data\":[]}")));
        subscription(10_000);
        payouts.planDue();
        payouts.processDue();
        assertThat(column("status")).isEqualTo("UNKNOWN");
        assertThat(attemptColumn("maybe_sent")).isEqualTo("true");

        jdbc.update("update payments.platform_accounts set payout_number_hash = 'ancien' where country = 'SN'");
        due();
        payouts.processDue();

        // Retenu : le même ordre n'est pas renvoyé, on le cherche seulement.
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
        assertThat(column("status")).isEqualTo("UNKNOWN");
        assertThat(attemptColumn("contact_id")).isEqualTo("contact-butiki");
    }

    private UUID subscription(long price) {
        UUID shopId = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into payments.payments (shop_id, id, purpose, platform_country, order_id, order_number, attempt,
                    method, currency, merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps,
                    shop_host, reference, status, deadline_at, expires_at)
                values (?, ?, 'SUBSCRIPTION', 'SN', ?, 'Essentiel', 1, 'WAVE', 'XOF', ?, 300, ? + 300, 150, 150,
                    'pro.butiki.ci', ?, 'SUCCEEDED', now(), now())
                """, shopId, id, UUID.randomUUID(), price, price, "S" + id);
        return id;
    }

    private static void accept(String status) {
        JEKO.stubFor(post(TRANSFERS).willReturn(okJson("""
                {"id":"wth-1","status":"%s","amount":{"amount":1000000,"currency":"XOF"},
                 "fees":{"amount":15000,"currency":"XOF"}}""".formatted(status))));
    }

    private static ResponseDefinitionBuilder error(int status, String id) {
        return aResponse()
                .withStatus(status)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"id\":\"" + id + "\"}");
    }

    private void due() {
        jdbc.update("update payments.platform_payouts set next_attempt_at = now() where country = 'SN'"
                + " and status not in ('PAID_OUT', 'BLOCKED')");
    }

    private int count(String from) {
        return jdbc.queryForObject("select count(*) from payments." + from, Integer.class);
    }

    private String column(String name) {
        return jdbc.queryForObject(
                "select " + name + "::text from payments.platform_payouts where country = 'SN'", String.class);
    }

    private String attemptColumn(String name) {
        return jdbc.queryForObject(
                "select a." + name + "::text from payments.platform_payout_attempts a"
                        + " join payments.platform_payouts p on p.id = a.payout_id where p.country = 'SN'"
                        + " order by a.number desc limit 1",
                String.class);
    }

    private String reference() {
        return jdbc.queryForObject(
                "select a.reference from payments.platform_payout_attempts a"
                        + " join payments.platform_payouts p on p.id = a.payout_id where p.country = 'SN'"
                        + " order by a.number desc limit 1",
                String.class);
    }
}
