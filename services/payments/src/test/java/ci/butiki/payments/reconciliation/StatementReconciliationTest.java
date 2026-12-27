package ci.butiki.payments.reconciliation;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.payments.TestcontainersConfiguration;
import ci.butiki.payments.secrets.SecretCipher;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Relevés lus chez un faux Jèko : écarts écrits, puis clos ; rien d'autre n'est modifié. */
@SpringBootTest(
        properties = {
            "butiki.payments.jeko.simulator=true",
            "butiki.payments.jeko.max-attempts=1",
            "butiki.payments.reconciliation.statement-pause=0ms"
        })
@Import(TestcontainersConfiguration.class)
@DirtiesContext
class StatementReconciliationTest {

    @RegisterExtension
    static final WireMockExtension JEKO = WireMockExtension.newInstance().build();

    @DynamicPropertySource
    static void jeko(DynamicPropertyRegistry registry) {
        registry.add("butiki.payments.jeko.base-url", JEKO::baseUrl);
    }

    @Autowired
    StatementReconciliation reconciliation;

    @Autowired
    StatementStore store;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SecretCipher cipher;

    @Autowired
    MeterRegistry meters;

    /**
     * La base est partagée avec les autres tests : leurs magasins épuiseraient la limite d'appels et, pendant la panne
     * simulée, ouvriraient le disjoncteur, qui ferait tenir le magasin du test pour illisible au passage suivant.
     */
    @BeforeEach
    void onlyTheShopOfTheTest() {
        jdbc.update("delete from payments.merchant_accounts");
    }

    @Test
    void gapsAreRecordedThenClosedWithoutTouchingMoney() {
        UUID shopId = merchant();
        String reference = payment(shopId, "FAILED");
        statement("""
                {"id":"txn-1","type":"payment","status":"success","reference":"%s",
                 "amount":{"amount":1041100,"currency":"XOF"},"createdAt":"%s"}""".formatted(
                        reference, Instant.now().minus(3, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS)));

        reconciliation.run();
        reconciliation.run();

        assertThat(open(shopId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "select kind from payments.statement_gaps where account = ?", String.class, shopId.toString()))
                .isEqualTo("NOT_SUCCEEDED_HERE");
        assertThat(meters.find("butiki.payments.reconciliation.statement.gaps")
                        .gauge()
                        .value())
                .isPositive();
        assertThat(jdbc.queryForObject("select status from payments.payments where shop_id = ?", String.class, shopId))
                .isEqualTo("FAILED");
        JEKO.verify(0, postRequestedFor(anyUrl()));

        // Un relevé illisible ne clôt rien.
        JEKO.stubFor(get(urlPathEqualTo("/partner_api/transactions"))
                .willReturn(aResponse().withStatus(500)));
        assertThat(reconciliation.run().unread()).isPositive();
        assertThat(open(shopId)).isEqualTo(1);

        // Le paiement traité à la main, le passage suivant clôt l'écart.
        jdbc.update("update payments.payments set status = 'SUCCEEDED' where shop_id = ?", shopId);
        statement("""
                {"id":"txn-1","type":"payment","status":"success","reference":"%s",
                 "amount":{"amount":1041100,"currency":"XOF"},"createdAt":"%s"}""".formatted(
                        reference, Instant.now().minus(3, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS)));
        reconciliation.run();

        assertThat(open(shopId)).isZero();
    }

    @Test
    void theStatementOfButikiAccountIsComparedToSubscriptions() {
        String reference = "P" + UUID.randomUUID();
        jdbc.update("""
                insert into payments.payments (shop_id, id, purpose, platform_country, order_id, order_number, attempt,
                    method, currency, merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps,
                    shop_host, reference, status, deadline_at, expires_at)
                values (?, ?, 'SUBSCRIPTION', 'BJ', ?, 'Essentiel', 1, 'WAVE', 'XOF', 10000, 300, 10300, 150, 150,
                    'pro.butiki.ci', ?, 'SUCCEEDED', now(), now())
                """, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), reference);

        var expected = store.ofPlatform("BJ", Instant.now().minus(1, ChronoUnit.DAYS), List.of());

        assertThat(expected).singleElement().satisfies(e -> {
            assertThat(e.reference()).isEqualTo(reference);
            assertThat(e.moved()).isTrue();
            assertThat(e.amount()).isEqualTo(10300);
        });
    }

    private void statement(String line) {
        JEKO.stubFor(get(urlPathEqualTo("/partner_api/transactions"))
                .willReturn(okJson("{\"total\":1,\"data\":[" + line + "]}")));
    }

    private long open(UUID shopId) {
        return jdbc.queryForObject(
                "select count(*) from payments.statement_gaps where account = ? and resolved_at is null",
                Long.class,
                shopId.toString());
    }

    private UUID merchant() {
        UUID shopId = UUID.randomUUID();
        var keyId = cipher.encrypt("key-1", shopId, "api_key_id_enc");
        var key = cipher.encrypt("valeur-marchande", shopId, "api_key_enc");
        jdbc.update("""
                insert into payments.merchant_accounts (shop_id, country, business_name, status, provider_store_id,
                    api_key_id_enc, api_key_enc, secret_key_version, payout_contact_id, payout_number_enc,
                    payout_number_hash, payout_number_masked)
                values (?, 'SN', 'Chez Awa', 'READY', 'magasin-1', ?, ?, ?, 'contact-1', ?, 'h', '**')
                """, shopId, keyId.data(), key.data(), key.keyVersion(), new byte[] {1});
        return shopId;
    }

    private String payment(UUID shopId, String status) {
        String reference = "P" + UUID.randomUUID();
        jdbc.update("""
                insert into payments.payments (shop_id, id, order_id, order_number, attempt, method, currency,
                    merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host,
                    reference, status, deadline_at, expires_at, created_at)
                values (?, ?, ?, 'CA-0001', 1, 'WAVE', 'XOF', 10000, 411, 10411, 250, 150, 'chez-awa.butiki.ci',
                    ?, ?, now(), now(), now() - interval '3 hours')
                """, shopId, UUID.randomUUID(), UUID.randomUUID(), reference, status);
        return reference;
    }
}
