package ci.butiki.payments.admin;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.payments.TestTokens;
import ci.butiki.payments.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Consultation par l'équipe, avec PostgreSQL réel : droits, filtres, pages et absence de secrets. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestTokens.class})
class AdminPaymentsTest {

    private static final String SHOP_NAME = "Chez Awa";

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TestTokens.Issuer tokens;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private final List<UUID> shops = new ArrayList<>();
    private final List<UUID> platformPayouts = new ArrayList<>();

    /** La base est partagée avec les autres tests : plus rien ne doit attendre une action après celui-ci. */
    @AfterEach
    void settle() {
        for (UUID shop : shops) {
            jdbc.update("update payments.payments set status = 'FAILED' where shop_id = ?", shop);
            jdbc.update(
                    "update payments.payouts set status = 'PAID_OUT', blocked_reason = null where shop_id = ?", shop);
            jdbc.update(
                    "update payments.refunds set status = 'COMPLETED', blocked_reason = null where shop_id = ?", shop);
        }
        for (UUID id : platformPayouts) {
            jdbc.update(
                    "update payments.platform_payouts set status = 'PAID_OUT', blocked_reason = null where id = ?", id);
        }
    }

    private UUID shop() {
        UUID shop = UUID.randomUUID();
        shops.add(shop);
        jdbc.update("""
                insert into payments.merchant_accounts
                    (shop_id, country, business_name, status, secret_key_version, payout_number_enc,
                     payout_number_hash, payout_number_masked)
                values (?, 'CI', ?, 'DRAFT', 1, ?, 'empreinte-reversement', '** 11')
                """, shop, SHOP_NAME, "chiffre-reversement".getBytes(StandardCharsets.UTF_8));
        return shop;
    }

    private UUID payment(UUID shop, String orderNumber, String status, Instant createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                insert into payments.payments
                    (shop_id, id, order_id, order_number, attempt, method, currency, merchant_amount, fee_amount,
                     gross_amount, collection_rate_bps, payout_rate_bps, shop_host, reference, redirect_url, status,
                     deadline_at, expires_at, payer_number_enc, payer_number_hash, payer_number_masked,
                     secret_key_version, created_at, updated_at)
                values (?, ?, ?, ?, 1, 'WAVE', 'XOF', 5000, 100, 5100, 100, 100, 'awa.butiki.ci', ?,
                        'https://pay.example/secret-lien', ?, ?, ?, ?, 'empreinte-payeur', '** 42', 1, ?, ?)
                """,
                shop,
                id,
                UUID.randomUUID(),
                orderNumber,
                "P" + id,
                status,
                Timestamp.from(createdAt),
                Timestamp.from(createdAt),
                "chiffre-payeur".getBytes(StandardCharsets.UTF_8),
                Timestamp.from(createdAt),
                Timestamp.from(createdAt));
        jdbc.update(
                "insert into payments.payment_events (shop_id, payment_id, position, type, detail)"
                        + " values (?, ?, 1, ?, '{\"attempt\":1}'::jsonb)",
                shop,
                id,
                status);
        return id;
    }

    private UUID blockedPayout(UUID shop, UUID payment) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into payments.payouts
                    (shop_id, id, payment_id, order_id, order_number, amount, currency, status, blocked_reason,
                     attempt_count)
                select shop_id, ?, id, order_id, order_number, merchant_amount, currency, 'BLOCKED',
                       'REVIEW_REQUIRED', 1
                from payments.payments where shop_id = ? and id = ?
                """, id, shop, payment);
        jdbc.update("""
                insert into payments.payout_attempts
                    (shop_id, payout_id, number, reference, contact_id, amount, status, provider_transfer_id)
                values (?, ?, 1, ?, 'contact-secret', 5000, 'OPEN', 'trf-123')
                """, shop, id, "V" + id);
        return id;
    }

    private UUID blockedRefund(UUID shop, UUID payment) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into payments.refunds
                    (shop_id, id, payment_id, order_id, order_number, amount, currency, mode, cause, status,
                     blocked_reason, contact_id)
                select shop_id, ?, id, order_id, order_number, merchant_amount, currency, 'TRANSFER_FROM_STORE',
                       'ORDER_REFUNDED', 'BLOCKED', 'REVIEW_REQUIRED', 'contact-secret'
                from payments.payments where shop_id = ? and id = ?
                """, id, shop, payment);
        return id;
    }

    private UUID blockedPlatformPayout() {
        UUID id = UUID.randomUUID();
        platformPayouts.add(id);
        jdbc.update("""
                insert into payments.platform_payouts
                    (id, country, business_day, chunk, amount, currency, status, blocked_reason)
                values (?, 'SN', date '2020-01-01', ?, 9000, 'XOF', 'BLOCKED', 'REVIEW_REQUIRED')
                """, id, (int) (Math.random() * 1_000_000));
        return id;
    }

    private String support() {
        return tokens.platform(UUID.randomUUID(), "SUPPORT", true, Instant.now());
    }

    private HttpResponse<String> call(String path, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode read(String path) throws Exception {
        var response = call(path, support());
        assertThat(response.statusCode()).as(path + " " + response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
        return json.readTree(response.body());
    }

    private static List<String> ids(JsonNode page) {
        return page.get("items").valueStream().map(i -> i.get("id").asString()).toList();
    }

    @Test
    void onlyThePlatformTeamWithTheSecondFactorReads() throws Exception {
        UUID account = UUID.randomUUID();
        UUID shop = shop();
        for (String path : List.of(
                "/admin/payments/summary",
                "/admin/payments/transactions",
                "/admin/payments/shops/" + shop + "/transactions/" + UUID.randomUUID(),
                "/admin/payments/payouts",
                "/admin/payments/refunds",
                "/admin/payments/accounts",
                "/admin/payments/platform-payouts")) {
            assertThat(call(path, null).statusCode()).as(path).isEqualTo(401);
            for (String token : List.of(
                    tokens.customer(account),
                    tokens.owner(account, shop),
                    tokens.platform(account, "SUPPORT", false, Instant.now()),
                    tokens.platform(account, "ADMIN", false, Instant.now()))) {
                assertThat(call(path, token).statusCode()).as(path).isEqualTo(403);
            }
        }
        assertThat(call("/admin/payments/summary", support()).statusCode()).isEqualTo(200);
        assertThat(call("/admin/payments/summary", tokens.platform(account, "ADMIN", true, Instant.now()))
                        .statusCode())
                .isEqualTo(200);
    }

    @Test
    void theDetailTellsTheStoryWithoutAnySecret() throws Exception {
        UUID shop = shop();
        UUID payment = payment(shop, "CA-7", "SUCCEEDED", Instant.now());
        blockedPayout(shop, payment);
        blockedRefund(shop, payment);

        var detail = read("/admin/payments/shops/" + shop + "/transactions/" + payment);
        assertThat(detail.at("/payment/transaction/shopName").asString()).isEqualTo(SHOP_NAME);
        assertThat(detail.at("/payment/payerNumberMasked").asString()).isEqualTo("** 42");
        assertThat(detail.at("/journal/0/detail/attempt").asInt()).isEqualTo(1);
        assertThat(detail.at("/payout/payout/blockedReason").asString()).isEqualTo("REVIEW_REQUIRED");
        assertThat(detail.at("/payout/attempts/0/providerTransferId").asString())
                .isEqualTo("trf-123");
        assertThat(detail.at("/refund/status").asString()).isEqualTo("BLOCKED");

        var bodies = new StringBuilder(detail.toString());
        for (String path : List.of("transactions", "payouts", "refunds")) {
            var page = read("/admin/payments/" + path + "?shopId=" + shop);
            assertThat(page.get("items")).hasSize(1);
            // Le numéro du payeur n'apparaît que dans le détail.
            assertThat(page.toString()).doesNotContain("** 42");
            bodies.append(page);
        }
        assertThat(bodies.toString())
                .doesNotContain("contact-secret", "contactId", "empreinte", "secret-lien", "Hash", "apiKey", "** 11")
                .doesNotContain("chiffre", "payerNumberEnc", "Y2hpZmZyZS");
    }

    @Test
    void anotherShopOrAnUnknownPaymentIsNotFound() throws Exception {
        UUID shop = shop();
        UUID payment = payment(shop, "CA-8", "SUCCEEDED", Instant.now());

        var response = call("/admin/payments/shops/" + shop() + "/transactions/" + payment, support());

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("\"code\":\"payment.not-found\"");
    }

    @Test
    void transactionsAreFilteredAndPaged() throws Exception {
        UUID shop = shop();
        Instant now = Instant.now();
        UUID recent = payment(shop, "CA-1", "SUCCEEDED", now.minusSeconds(10));
        UUID older = payment(shop, "CA-2", "FAILED", now.minusSeconds(20));
        UUID ancient = payment(shop, "CA-3", "SUCCEEDED", now.minus(Duration.ofDays(200)));
        UUID mismatch = payment(shop, "CA-4", "AMOUNT_MISMATCH", now.minus(Duration.ofDays(120)));
        String base = "/admin/payments/transactions";

        var first = read(base + "?shopId=" + shop + "&limit=2");
        assertThat(ids(first)).containsExactly(recent.toString(), older.toString());
        assertThat(first.get("hasMore").asBoolean()).isTrue();
        var second = read(base + "?shopId=" + shop + "&limit=2&offset=2");
        assertThat(ids(second)).containsExactly(mismatch.toString(), ancient.toString());
        assertThat(second.get("hasMore").asBoolean()).isFalse();

        assertThat(ids(read(base + "?shopId=" + shop + "&status=FAILED"))).containsExactly(older.toString());
        assertThat(ids(read(base + "?shopId=" + shop + "&orderNumber=CA-3"))).containsExactly(ancient.toString());
        assertThat(ids(read(base + "?shopId=" + shop + "&purpose=SUBSCRIPTION")))
                .isEmpty();
        assertThat(ids(read(base + "?shopId=" + shop + "&to=" + now.minus(Duration.ofDays(150)))))
                .containsExactly(ancient.toString());
        assertThat(ids(read(base + "?limit=100")))
                .contains(recent.toString())
                .doesNotContain(ancient.toString(), mismatch.toString());
        assertThat(ids(read(base + "?status=AMOUNT_MISMATCH&limit=100"))).contains(mismatch.toString());
        assertThat(read(base + "?limit=1000").get("limit").asInt()).isEqualTo(100);
    }

    @Test
    void invalidFiltersAreRefused() throws Exception {
        for (String path : List.of(
                "transactions?status=BIDON",
                "transactions?shopId=abc",
                "transactions?from=hier",
                "transactions?from=2026-01-01T00:00:00Z&to=2026-12-01T00:00:00Z",
                "transactions?from=2026-02-01T00:00:00Z&to=2026-01-01T00:00:00Z",
                "payouts?blockedReason=BIDON",
                "refunds?status=BIDON",
                "platform-payouts?country=civ")) {
            var response = call("/admin/payments/" + path, support());
            assertThat(response.statusCode()).as(path).isEqualTo(400);
            assertThat(response.body()).contains("\"code\":\"payment.invalid-filter\"");
        }
    }

    @Test
    void whatWaitsForTheTeamIsCountedAndListed() throws Exception {
        var before = read("/admin/payments/summary");
        UUID shop = shop();
        UUID payment = payment(shop, "CA-9", "SUCCEEDED", Instant.now());
        UUID payout = blockedPayout(shop, payment);
        UUID refund = blockedRefund(shop, payment);
        UUID platform = blockedPlatformPayout();
        payment(shop, "CA-10", "AMOUNT_MISMATCH", Instant.now());
        payment(shop, "CA-11", "SUCCEEDED", Instant.now().minus(Duration.ofDays(2)));

        var after = read("/admin/payments/summary");
        for (String pointer : List.of(
                "/payouts/blocked/REVIEW_REQUIRED",
                "/refunds/blocked/REVIEW_REQUIRED",
                "/platformPayouts/blocked/REVIEW_REQUIRED",
                "/amountMismatches",
                "/orphanPayments")) {
            assertThat(after.at(pointer).asLong(0))
                    .as(pointer)
                    .isEqualTo(before.at(pointer).asLong(0) + 1);
        }

        String filter = "status=BLOCKED&blockedReason=REVIEW_REQUIRED&shopId=" + shop;
        var payouts = read("/admin/payments/payouts?" + filter);
        assertThat(ids(payouts)).containsExactly(payout.toString());
        assertThat(payouts.at("/items/0/providerTransferId").asString()).isEqualTo("trf-123");
        assertThat(ids(read("/admin/payments/refunds?" + filter))).containsExactly(refund.toString());
        assertThat(ids(read("/admin/payments/platform-payouts?country=SN&status=BLOCKED&limit=100")))
                .contains(platform.toString());
    }
}
