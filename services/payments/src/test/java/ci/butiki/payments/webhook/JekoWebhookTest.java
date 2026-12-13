package ci.butiki.payments.webhook;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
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
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** De la réception d'un webhook à la lecture du résultat chez un faux Jèko, avec PostgreSQL réel. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.payments.jeko.simulator=true",
            "butiki.payments.jeko.api-key-id=id-societe",
            "butiki.payments.jeko.api-key=cle-societe",
            "butiki.payments.jeko.max-attempts=1"
        })
@Import(TestcontainersConfiguration.class)
class JekoWebhookTest {

    private static final String SECRET = "valeur-de-signature";
    private static final String TRANSACTION = "TRANSACTION_COMPLETED";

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
    WebhookJob job;

    private final HttpClient http = HttpClient.newHttpClient();

    private UUID shopId;
    private String requestId;
    private String reference;

    @BeforeEach
    void shop() {
        // La file est commune : les webhooks laissés par un autre test ne doivent pas revenir.
        jdbc.update("update payments.webhook_inbox set processed_at = now() where processed_at is null");
        shopId = UUID.randomUUID();
        requestId = "jeko-" + shopId;
        reference = "P" + UUID.randomUUID().toString().replace("-", "");
        var keyId = cipher.encrypt("id-marchand", shopId, "api_key_id_enc");
        var key = cipher.encrypt("valeur-marchande", shopId, "api_key_enc");
        var secret = cipher.encrypt(SECRET, shopId, "webhook_secret_enc");
        var number = cipher.encrypt("+2250701020304", shopId, "payout_number_enc");
        jdbc.update(
                """
                insert into payments.merchant_accounts (shop_id, country, business_name, status, provider_store_id,
                    api_key_id_enc, api_key_enc, webhook_secret_enc, secret_key_version, payout_contact_id,
                    payout_number_enc, payout_number_hash, payout_number_masked)
                values (?, 'CI', 'Chez Awa', 'READY', ?, ?, ?, ?, ?, 'contact-1', ?, 'empreinte', '+225********04')
                """,
                shopId,
                "magasin-" + shopId,
                keyId.data(),
                key.data(),
                secret.data(),
                key.keyVersion(),
                number.data());
    }

    @Test
    void aDoubledWebhookConfirmsThePaymentOnce() throws Exception {
        requestedPayment();
        jekoSays("success");
        String body = completed("");

        assertThat(send(TRANSACTION, body, sign(body, SECRET))).isEqualTo(200);
        assertThat(send(TRANSACTION, body, sign(body, SECRET))).isEqualTo(200);
        job.processDue();

        assertThat(status()).isEqualTo("SUCCEEDED");
        assertThat(inbox("processed_at is not null and last_error is null")).isEqualTo(1);

        // Reçu une troisième fois, puis sous un autre corps : rien ne change.
        send(TRANSACTION, body, sign(body, SECRET));
        String other = completed(",\"executedAt\":\"2026-12-12T10:00:00Z\"");
        send(TRANSACTION, other, sign(other, SECRET));
        job.processDue();

        assertThat(inbox("processed_at is not null")).isEqualTo(2);
        assertThat(confirmations()).isEqualTo(1);
        JEKO.verify(1, getRequestedFor(urlEqualTo("/partner_api/payment_requests/" + requestId)));
    }

    @Test
    void aTransactionWebhookReachesThePayoutAsWellAsThePayment() throws Exception {
        requestedPayment();
        jekoSays("success");
        String transfer = submittedPayout();
        JEKO.stubFor(get("/partner_api/transfers/wth-1").willReturn(okJson("""
                {"id":"wth-1","reference":"%s","status":"success","amount":{"amount":1000000,"currency":"XOF"},
                 "fees":{"amount":15000,"currency":"XOF"}}""".formatted(transfer))));
        String payment = completed("");
        String payout = "{\"transactionDetails\":{\"id\":\"wth-1\",\"reference\":\"%s\"}}".formatted(transfer);

        send(TRANSACTION, payout, sign(payout, SECRET));
        send(TRANSACTION, payment, sign(payment, SECRET));
        job.processDue();

        assertThat(jdbc.queryForObject("select status from payments.payouts where shop_id = ?", String.class, shopId))
                .isEqualTo("PAID_OUT");
        assertThat(jdbc.queryForObject(
                        "select status from payments.payments where shop_id = ? and reference = ?",
                        String.class,
                        shopId,
                        reference))
                .isEqualTo("SUCCEEDED");
        assertThat(inbox("processed_at is not null and last_error is null")).isEqualTo(2);
    }

    @Test
    void aWrongSignatureIsRefusedAndNothingIsKept() throws Exception {
        requestedPayment();
        String body = completed("");

        assertThat(send(TRANSACTION, body, sign(body, "autre-secret"))).isEqualTo(401);
        assertThat(send(TRANSACTION, body + " ", sign(body, SECRET))).isEqualTo(401);
        assertThat(send(TRANSACTION, body, null)).isEqualTo(401);
        assertThat(send(TRANSACTION, body, "pas-de-l-hexadecimal")).isEqualTo(401);
        // Le secret d'une boutique ne vaut pas pour une autre.
        shopId = UUID.randomUUID();
        assertThat(send(TRANSACTION, body, sign(body, SECRET))).isEqualTo(401);

        assertThat(jdbc.queryForObject("""
                        select count(*) from payments.webhook_inbox where body::text like ?""", Integer.class, "%" + reference + "%"))
                .isZero();
    }

    @Test
    void anOversizedOrUnreadableBodyIsRefused() throws Exception {
        String large = "{\"note\":\"" + "a".repeat(70_000) + "\"}";
        assertThat(send(TRANSACTION, large, sign(large, SECRET))).isEqualTo(413);
        assertThat(send(TRANSACTION, "{oups", sign("{oups", SECRET))).isEqualTo(400);
        assertThat(send(TRANSACTION, "", sign("", SECRET))).isEqualTo(400);
        assertThat(send(TRANSACTION, "[]", sign("[]", SECRET))).isEqualTo(400);
        assertThat(inbox("true")).isZero();
    }

    @Test
    void theBodyIsNeverBelieved() throws Exception {
        requestedPayment();
        jekoSays("pending");
        String body = completed("");

        send(TRANSACTION, body, sign(body, SECRET));
        job.processDue();

        assertThat(status()).isEqualTo("REQUESTED");
        assertThat(confirmations()).isZero();
        assertThat(inbox("processed_at is null and attempts = 1 and next_attempt_at > now()"))
                .isEqualTo(1);
    }

    @Test
    void aSuccessWithoutItsAmountConfirmsNothing() throws Exception {
        requestedPayment();
        JEKO.stubFor(get("/partner_api/payment_requests/" + requestId)
                .willReturn(okJson("{\"id\":\"%s\",\"status\":\"success\"}".formatted(requestId))));
        String body = completed("");

        send(TRANSACTION, body, sign(body, SECRET));
        job.processDue();

        assertThat(status()).isEqualTo("REQUESTED");
        assertThat(confirmations()).isZero();
        assertThat(inbox("processed_at is null and attempts = 1")).isEqualTo(1);
    }

    @Test
    void anUnreadableResultIsTriedAgainThenLeftToThePoller() throws Exception {
        requestedPayment();
        jdbc.update("update payments.payments set status = 'EXPIRED' where shop_id = ?", shopId);
        JEKO.stubFor(get("/partner_api/payment_requests/" + requestId)
                .willReturn(aResponse().withStatus(500)));
        String body = completed("");
        send(TRANSACTION, body, sign(body, SECRET));

        for (int attempt = 0; attempt < 5; attempt++) {
            jdbc.update("update payments.webhook_inbox set next_attempt_at = now() where shop_id = ?", shopId);
            job.processDue();
        }

        assertThat(inbox("processed_at is not null and attempts = 5 and last_error = 'unresolved'"))
                .isEqualTo(1);
        // Les lectures infructueuses dues au webhook n'avancent pas vers l'abandon.
        assertThat(jdbc.queryForObject(
                        "select status || ':' || check_count from payments.payments where shop_id = ?",
                        String.class,
                        shopId))
                .isEqualTo("EXPIRED:0");
    }

    @Test
    void anUnknownEventIsFiled() throws Exception {
        String body = "{\"id\":\"%s\"}".formatted(shopId);

        assertThat(send("ESCROW_HELD", body, sign(body, SECRET))).isEqualTo(200);
        job.processDue();

        assertThat(inbox("processed_at is not null")).isEqualTo(1);
    }

    @Test
    void aCompletedVerificationOpensTheAccount() throws Exception {
        // Vérification en cours dont les lectures planifiées ont cessé.
        jdbc.update("""
                update payments.merchant_accounts set status = 'KYC_PENDING', kyc_status = 'PENDING',
                    payout_contact_id = null, compliance_verification_id = 'c-1',
                    kyc_started_at = now() - interval '30 days'
                where shop_id = ?""", shopId);
        JEKO.stubFor(get("/partner_api/service_providers/compliance_verifications/c-1")
                .willReturn(okJson("""
                        {"id":"c-1","type":"kyc","status":"succeeded","merchantBusinessId":"biz",
                         "url":"https://business.jeko.africa/verification/c-1"}""")));
        JEKO.stubFor(post("/partner_api/contacts").willReturn(okJson("{\"id\":\"contact-2\"}")));
        String body = "{\"id\":\"c-1\",\"status\":\"succeeded\",\"shop\":\"%s\"}".formatted(shopId);

        send("COMPLIANCE_VERIFICATION_COMPLETED", body, sign(body, SECRET));
        job.processDue();

        assertThat(jdbc.queryForObject(
                        "select status from payments.merchant_accounts where shop_id = ?", String.class, shopId))
                .isEqualTo("READY");
        assertThat(inbox("processed_at is not null and last_error is null")).isEqualTo(1);
    }

    private void requestedPayment() {
        jdbc.update("""
                insert into payments.payments (shop_id, id, order_id, order_number, attempt, method, currency,
                    merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host,
                    reference, provider_request_id, status, deadline_at, expires_at, requested_at, last_checked_at)
                values (?, ?, ?, 'CA-0001', 1, 'WAVE', 'XOF', 10000, 411, 10411, 250, 150, 'chez-awa.butiki.ci',
                    ?, ?, 'REQUESTED', now() + interval '10 minutes', now() + interval '11 minutes', now(), now())
                """, shopId, UUID.randomUUID(), UUID.randomUUID(), reference, requestId);
    }

    /** Un reversement accepté par Jèko, d'une autre commande ; rend sa référence. */
    private String submittedPayout() {
        UUID paymentId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID payoutId = UUID.randomUUID();
        String transfer = "V" + UUID.randomUUID().toString().replace("-", "");
        jdbc.update("""
                insert into payments.payments (shop_id, id, order_id, order_number, attempt, method, currency,
                    merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host,
                    reference, status, deadline_at, expires_at)
                values (?, ?, ?, 'CA-0002', 1, 'WAVE', 'XOF', 10000, 411, 10411, 250, 150, 'chez-awa.butiki.ci',
                    ?, 'SUCCEEDED', now(), now())
                """, shopId, paymentId, orderId, "P" + paymentId);
        jdbc.update("""
                insert into payments.payouts (shop_id, id, payment_id, order_id, order_number, amount, currency,
                    status, attempt_count)
                values (?, ?, ?, ?, 'CA-0002', 10000, 'XOF', 'SUBMITTED', 1)
                """, shopId, payoutId, paymentId, orderId);
        jdbc.update("""
                insert into payments.payout_attempts (shop_id, payout_id, number, reference, contact_id, amount,
                    status, maybe_sent, provider_transfer_id)
                values (?, ?, 1, ?, 'contact-1', 10000, 'OPEN', true, 'wth-1')
                """, shopId, payoutId, transfer);
        return transfer;
    }

    private void jekoSays(String status) {
        String transaction = "success".equals(status) ? """
                ,"transaction":{"id":"tx-1","type":"payment","status":"success",
                  "amount":{"amount":1041100,"currency":"XOF"},"fees":{"amount":26100,"currency":"XOF"},
                  "counterpartIdentifier":"+2250700000099"}""" : "";
        JEKO.stubFor(get("/partner_api/payment_requests/" + requestId)
                .willReturn(okJson("""
                {"id":"%s","status":"%s"%s}""".formatted(requestId, status, transaction))));
    }

    private String completed(String extra) {
        return "{\"id\":\"tx-1\",\"status\":\"success\",\"transactionDetails\":{\"id\":\"%s\",\"reference\":\"%s\"}%s}"
                .formatted(requestId, reference, extra);
    }

    private int send(String event, String body, String signature) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/webhooks/jeko/" + shopId))
                .header("Content-Type", "application/json")
                .header("Jeko-Event", event)
                // Un cookie de session ne doit rien changer : ni jeton ni CSRF ne sont attendus.
                .header("Cookie", "butiki_access=perime")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (signature != null) {
            request.header("Jeko-Signature", signature);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.discarding())
                .statusCode();
    }

    private static String sign(String body, String secret) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }

    private int inbox(String condition) {
        return jdbc.queryForObject(
                "select count(*) from payments.webhook_inbox where shop_id = ? and " + condition,
                Integer.class,
                shopId);
    }

    private String status() {
        return jdbc.queryForObject("select status from payments.payments where shop_id = ?", String.class, shopId);
    }

    private int confirmations() {
        return jdbc.queryForObject(
                "select count(*) from payments.outbox_events where shop_id = ? and type = 'payments.payment.confirmed'",
                Integer.class,
                shopId);
    }
}
