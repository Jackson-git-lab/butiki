package ci.butiki.jekosim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Pannes à la demande et reprises des webhooks. */
class FaultsTest extends SimTest {

    @Test
    void serverErrorRateLimitAndLatency() throws Exception {
        var merchant = merchant("+2250700000001");

        fault(Map.of("type", "SERVER_ERROR", "path", "/stores"));
        assertThat(get("/partner_api/stores", merchant.key()).status()).isEqualTo(500);
        assertThat(get("/partner_api/stores", merchant.key()).status()).isEqualTo(200);

        fault(Map.of("type", "LATENCY", "delayMs", 300));
        long start = System.nanoTime();
        assertThat(get("/partner_api/stores", merchant.key()).status()).isEqualTo(200);
        assertThat(System.nanoTime() - start).isGreaterThan(300_000_000L);

        fault(Map.of("type", "RATE_LIMIT"));
        assertThat(get("/partner_api/stores", merchant.key()).status()).isEqualTo(429);
        assertThat(get("/partner_api/service_providers/locations", PARTNER).status())
                .isEqualTo(429);
        assertThat(get("/sim/state", null).body().get("rateLimited").asBoolean())
                .isTrue();
    }

    @Test
    void cutTransferIsRecordedAndTheSameReferenceIsRefused() throws Exception {
        var merchant = merchant("+2250700000002");
        paid(merchant, 100_000, "P-reference-1");
        var body = transfer(contact(merchant), 50_000, "V-reference-1");

        fault(Map.of("type", "CUT", "path", "/transfers"));
        assertThatThrownBy(() -> post("/partner_api/transfers", merchant.key(), body))
                .isInstanceOf(IOException.class);

        assertThat(post("/partner_api/transfers", merchant.key(), body).status())
                .isEqualTo(409);

        fault(Map.of("type", "CUT", "path", "/transfers", "processed", false));
        var other = transfer(contact(merchant), 10_000, "V-reference-2");
        assertThatThrownBy(() -> post("/partner_api/transfers", merchant.key(), other))
                .isInstanceOf(IOException.class);
        assertThat(post("/partner_api/transfers", merchant.key(), other).status())
                .isEqualTo(200);
    }

    @Test
    void refusedTransfers() throws Exception {
        var merchant = merchant("+2250700000003");
        paid(merchant, 100_000, "P-reference-2");
        nextWebhook();
        String contactId = contact(merchant);

        fault(Map.of("type", "TRANSFER_COMPLIANCE_REQUIRED"));
        var compliance = post("/partner_api/transfers", merchant.key(), transfer(contactId, 50_000, "V-reference-3"));
        assertThat(compliance.body().get("id").asString()).isEqualTo("cash_out_compliance_level_required");

        fault(Map.of("type", "TRANSFER_INVALID_NUMBER"));
        var number = post("/partner_api/transfers", merchant.key(), transfer(contactId, 50_000, "V-reference-3"));
        assertThat(number.body().get("id").asString()).isEqualTo("transfer_failed");

        long before = balance(merchant);
        fault(Map.of("type", "TRANSFER_ERROR"));
        var accepted = post("/partner_api/transfers", merchant.key(), transfer(contactId, 50_000, "V-reference-3"));
        assertThat(accepted.body().get("status").asString()).isEqualTo("pending");
        assertThat(json(nextWebhook().body()).get("status").asString()).isEqualTo("error");
        assertThat(balance(merchant)).isEqualTo(before);
    }

    @Test
    void amountMismatchAndDelayedPayment() throws Exception {
        var merchant = merchant("+2250700000004");

        fault(Map.of("type", "AMOUNT_MISMATCH"));
        String mismatched = paid(merchant, 100_000, "P-reference-3");
        assertThat(get("/partner_api/payment_requests/" + mismatched, merchant.key())
                        .body()
                        .at("/transaction/amount/amount")
                        .asLong())
                .isEqualTo(100_100);
        nextWebhook();

        fault(Map.of("type", "PAYMENT_DELAYED", "delaySeconds", 1));
        String delayed = paid(merchant, 100_000, "P-reference-4");
        String path = "/partner_api/payment_requests/" + delayed;
        assertThat(get(path, merchant.key()).body().get("status").asString()).isEqualTo("pending");
        nextWebhook();
        assertThat(get(path, merchant.key()).body().get("status").asString()).isEqualTo("success");
    }

    @Test
    void lostDuplicatedUnorderedAndBadlySignedWebhooks() throws Exception {
        var merchant = merchant("+2250700000005");

        fault(Map.of("type", "WEBHOOK_LOST"));
        paid(merchant, 10_000, "P-lost-1");
        assertNoWebhook();

        fault(Map.of("type", "WEBHOOK_DUPLICATE"));
        paid(merchant, 10_000, "P-twice-1");
        assertThat(nextWebhook().body()).isEqualTo(nextWebhook().body());

        fault(Map.of("type", "WEBHOOK_OUT_OF_ORDER"));
        paid(merchant, 10_000, "P-first-1");
        assertNoWebhook();
        paid(merchant, 10_000, "P-second-1");
        assertThat(reference(nextWebhook())).isEqualTo("P-second-1");
        assertThat(reference(nextWebhook())).isEqualTo("P-first-1");

        fault(Map.of("type", "WEBHOOK_BAD_SIGNATURE"));
        paid(merchant, 10_000, "P-forged-1");
        var forged = nextWebhook();
        assertThat(forged.signature()).isNotEqualTo(Webhooks.sign(forged.body(), merchant.secret()));
    }

    @Test
    void webhookIsRetriedOnServerErrorOnly() throws Exception {
        var merchant = merchant("+2250700000006");

        ANSWERS.add(500);
        ANSWERS.add(429);
        ANSWERS.add(503);
        paid(merchant, 10_000, "P-retried-1");
        nextWebhook();
        nextWebhook();
        nextWebhook();
        assertNoWebhook();

        ANSWERS.add(400);
        paid(merchant, 10_000, "P-refused-1");
        nextWebhook();
        assertNoWebhook();
    }

    private String reference(Received received) {
        return json(received.body()).at("/transactionDetails/reference").asString();
    }
}
