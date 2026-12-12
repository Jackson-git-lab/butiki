package ci.butiki.jekosim;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

/** Parcours nominaux et refus documentés. */
class ContractTest extends SimTest {

    @Test
    void merchantIsOnboardedPaidAndPaidOut() throws Exception {
        var merchant = merchant("+2250700000001");
        var assigned = put(
                "/partner_api/service_providers/business_links/" + merchant.businessId() + "/fee_catalog",
                PARTNER,
                Map.of("feeCatalogId", "00000000-0000-4000-8000-000000000001"));
        assertThat(assigned.status()).isEqualTo(200);
        approveCompliance(merchant);

        // 10 411 F payés, 2,5 % arrondis au franc supérieur : 261 F
        String paymentId = paid(merchant, 1_041_100, "P-reference-1");

        var webhook = nextWebhook();
        assertThat(webhook.event()).isEqualTo("TRANSACTION_COMPLETED");
        assertThat(webhook.version()).isEqualTo("1");
        assertThat(webhook.signature()).isEqualTo(hmac(webhook.body(), merchant.secret()));
        assertThat(json(webhook.body()).at("/transactionDetails/id").asString()).isEqualTo(paymentId);
        assertThat(json(webhook.body()).at("/transactionDetails/reference").asString())
                .isEqualTo("P-reference-1");

        var payment = get("/partner_api/payment_requests/" + paymentId, merchant.key());
        assertThat(payment.body().get("status").asString()).isEqualTo("success");
        assertThat(payment.body().at("/transaction/amount/amount").asLong()).isEqualTo(1_041_100);
        assertThat(payment.body().at("/transaction/fees/amount").asLong()).isEqualTo(26_100);
        assertThat(balance(merchant)).isEqualTo(1_015_000);

        var transfer =
                post("/partner_api/transfers", merchant.key(), transfer(contact(merchant), 1_000_000, "V-reference-1"));
        assertThat(transfer.status()).isEqualTo(200);
        assertThat(transfer.body().get("status").asString()).isEqualTo("pending");
        assertThat(transfer.body().at("/fees/amount").asLong()).isEqualTo(15_000);

        var done = json(nextWebhook().body());
        assertThat(done.get("status").asString()).isEqualTo("success");
        assertThat(done.get("transactionType").asString()).isEqualTo("transfer");
        assertThat(done.at("/transactionDetails/id").asString())
                .isEqualTo(transfer.body().get("id").asString());
        assertThat(balance(merchant)).isZero();

        var byId = get("/partner_api/transfers/" + transfer.body().get("id").asString(), merchant.key());
        assertThat(byId.body().get("status").asString()).isEqualTo("success");

        var listed = get("/partner_api/transactions?limit=1", merchant.key()).body();
        assertThat(listed.get("total").asInt()).isEqualTo(2);
        assertThat(listed.at("/data/0/reference").asString()).isEqualTo("V-reference-1");
        assertThat(listed.at("/data/0/status").asString()).isEqualTo("success");
    }

    @Test
    void complianceRefusalAndKybOrder() throws Exception {
        var merchant = merchant("+2250700000002");
        String path = "/partner_api/service_providers/compliance_verifications";
        var kyb = post(path, PARTNER, Map.of("type", "kyb", "merchantBusinessId", merchant.businessId()));
        assertThat(kyb.body().get("id").asString()).isEqualTo("kyc_required");

        var request = Map.of(
                "type", "kyc",
                "merchantBusinessId", merchant.businessId(),
                "callbackUrl", "https://boutique.example/retour");
        var first = post(path, PARTNER, request);
        assertThat(first.status()).isEqualTo(201);
        assertThat(post(path, PARTNER, request).status()).isEqualTo(200);

        String id = first.body().get("id").asString();
        assertThat(get("/sim/compliance/" + id, null).raw().body()).contains("Valider", "Refuser", "&lt;Awa&gt;");
        var rejected = submit("/sim/compliance/" + id + "/reject", Map.of());
        assertThat(rejected.raw().headers().firstValue("Location")).contains("https://boutique.example/retour");
        assertThat(json(nextWebhook().body()).get("status").asString()).isEqualTo("failed");
        assertThat(get(path + "/" + id, PARTNER).body().get("status").asString())
                .isEqualTo("failed");
    }

    @Test
    void keysAreLimitedToTheirRoutesAndStore() throws Exception {
        var first = merchant("+2250700000003");
        var second = merchant("+2250700000004");

        assertThat(get("/partner_api/stores", null).status()).isEqualTo(401);
        assertThat(get("/partner_api/stores", new Key(first.key().id(), "autre"))
                        .status())
                .isEqualTo(401);
        assertThat(get("/partner_api/stores", PARTNER).status()).isEqualTo(403);
        assertThat(get("/partner_api/service_providers/locations", first.key()).status())
                .isEqualTo(403);
        assertThat(get("/partner_api/service_providers/locations", PARTNER).status())
                .isEqualTo(200);
        assertThat(get("/partner_api/service_providers/activities", PARTNER).status())
                .isEqualTo(200);

        String otherStore =
                get("/partner_api/stores", second.key()).body().at("/0/id").asString();
        assertThat(get("/partner_api/stores/" + otherStore + "/balance", first.key())
                        .status())
                .isEqualTo(403);
        String id = paid(second, 10_000, "P-reference-2");
        assertThat(get("/partner_api/payment_requests/" + id, first.key()).status())
                .isEqualTo(404);
    }

    @Test
    void invalidRequestsAreRefused() throws Exception {
        String onboard = "/partner_api/service_providers/business_onboarding";
        var taken = post(onboard, PARTNER, onboarding("+2250700000409"));
        assertThat(taken.status()).isEqualTo(409);
        assertThat(taken.body().get("id").asString()).isEqualTo("phone_already_in_use");
        assertThat(post(onboard, PARTNER, Map.of()).status()).isEqualTo(422);

        var merchant = merchant("+2250700000005");
        String path = "/partner_api/payment_requests";
        assertThat(post(path, merchant.key(), paymentRequest(10_050, "P-reference-3"))
                        .status())
                .isEqualTo(422);
        assertThat(post(path, merchant.key(), paymentRequest(10_000, "P1")).status())
                .isEqualTo(422);
        var insecure = mapper.writeValueAsString(paymentRequest(10_000, "P-reference-3"))
                .replace("https://boutique.example/ok", "http://boutique.example/ok");
        assertThat(post(path, merchant.key(), mapper.readTree(insecure)).status())
                .isEqualTo(422);

        assertThat(post(path, merchant.key(), paymentRequest(10_000, "P-reference-3"))
                        .status())
                .isEqualTo(200);
        var duplicate = post(path, merchant.key(), paymentRequest(10_000, "P-reference-3"));
        assertThat(duplicate.status()).isEqualTo(409);
        assertThat(duplicate.body().get("id").asString()).isEqualTo("payment_request_exists_with_reference");

        var broke =
                post("/partner_api/transfers", merchant.key(), transfer(contact(merchant), 10_000, "V-reference-3"));
        assertThat(broke.status()).isEqualTo(400);
        assertThat(broke.body().get("id").asString()).isEqualTo("insufficient_balance");
    }

    @Test
    void failedOrAbandonedPaymentSendsNoWebhook() throws Exception {
        var merchant = merchant("+2250700000006");
        var created = post("/partner_api/payment_requests", merchant.key(), paymentRequest(10_000, "P-reference-4"));
        String id = created.body().get("id").asString();
        assertThat(created.body().get("redirectUrl").asString()).endsWith("/sim/pay/" + id);
        assertThat(get("/sim/pay/" + id, null).raw().body())
                .contains("Payer", "Échouer", "Abandonner", "Payer un autre montant");

        submit("/sim/pay/" + id + "/abandon", Map.of());
        var pending = get("/partner_api/payment_requests/" + id, merchant.key());
        assertThat(pending.body().get("status").asString()).isEqualTo("pending");
        assertThat(pending.raw().headers().firstValue("Retry-After")).contains("60");

        var failed = submit("/sim/pay/" + id + "/fail", Map.of());
        assertThat(failed.raw().headers().firstValue("Location")).contains("https://boutique.example/ko");
        assertThat(get("/partner_api/payment_requests/" + id, merchant.key())
                        .body()
                        .get("status")
                        .asString())
                .isEqualTo("error");
        assertNoWebhook();
    }

    private void approveCompliance(Merchant merchant) throws Exception {
        var started = post(
                "/partner_api/service_providers/compliance_verifications",
                PARTNER,
                Map.of("type", "kyc", "merchantBusinessId", merchant.businessId()));
        submit("/sim/compliance/" + started.body().get("id").asString() + "/approve", Map.of());
        var webhook = nextWebhook();
        assertThat(webhook.event()).isEqualTo("COMPLIANCE_VERIFICATION_COMPLETED");
        assertThat(json(webhook.body()).get("status").asString()).isEqualTo("succeeded");
    }

    @Test
    void eachMerchantSubscribesAndSignsWithItsOwnSecret() throws Exception {
        var first = merchant("+2250700000007");
        var second = merchant("+2250700000008");
        assertThat(first.secret()).isNotEqualTo(second.secret());

        paid(second, 10_000, "P-reference-7");
        var webhook = nextWebhook();
        assertThat(webhook.signature()).isEqualTo(hmac(webhook.body(), second.secret()));

        var request = Map.of("merchantBusinessId", first.businessId(), "url", WEBHOOK_URL);
        var again = post(SUBSCRIPTIONS, PARTNER, request);
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.body().get("id").asString()).isEqualTo("max_webhook_subscriptions_reached");
        assertThat(post(SUBSCRIPTIONS, first.key(), request).status()).isEqualTo(403);
        assertThat(post(
                                SUBSCRIPTIONS,
                                PARTNER,
                                Map.of("merchantBusinessId", first.businessId(), "url", "http://boutique.example"))
                        .status())
                .isEqualTo(422);
        assertThat(post(SUBSCRIPTIONS, PARTNER, Map.of("merchantBusinessId", "inconnu", "url", WEBHOOK_URL))
                        .status())
                .isEqualTo(401);

        var listed = get(SUBSCRIPTIONS + "?merchantBusinessId=" + first.businessId(), PARTNER);
        assertThat(listed.body().at("/0/secret").isMissingNode()).isTrue();
        String id = listed.body().at("/0/id").asString();
        assertThat(delete(SUBSCRIPTIONS + "/" + id + "?merchantBusinessId=" + first.businessId(), PARTNER)
                        .status())
                .isEqualTo(200);
        assertThat(delete(SUBSCRIPTIONS + "/" + id + "?merchantBusinessId=" + first.businessId(), PARTNER)
                        .status())
                .isEqualTo(404);

        // Sans abonnement, plus aucun webhook.
        paid(first, 10_000, "P-reference-8");
        assertNoWebhook();
    }

    private static String hmac(byte[] body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body));
    }
}
