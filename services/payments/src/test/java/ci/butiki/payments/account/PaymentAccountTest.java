package ci.butiki.payments.account;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.payments.TestTokens;
import ci.butiki.payments.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Inscription et vérification d'identité, contre un faux Jèko et un faux Commerce, avec PostgreSQL réel. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.payments.jeko.simulator=true",
            "butiki.payments.jeko.api-key-id=id-societe",
            "butiki.payments.jeko.api-key=cle-societe",
            "butiki.payments.jeko.max-attempts=1",
            // Le contexte est partagé par tous les tests : le limiteur d'appels ne doit pas les faire échouer.
            "butiki.payments.jeko.requests-per-minute=100000",
            "butiki.payments.jeko.requests-per-five-minutes=100000",
            "butiki.payments.online.CI.fee-catalog-id=catalogue-1",
            // La tâche planifiée est déclenchée à la main par le test.
            "butiki.payments.account.poll-delay=1h",
            "butiki.payments.closure.poll-delay=1h"
        })
@Import({TestcontainersConfiguration.class, TestTokens.class})
@ExtendWith(OutputCaptureExtension.class)
class PaymentAccountTest {

    private static final String SP = "/partner_api/service_providers";
    private static final String SUBSCRIPTIONS = SP + "/business_webhook_subscriptions";

    @RegisterExtension
    static final WireMockExtension REMOTE = WireMockExtension.newInstance().build();

    @DynamicPropertySource
    static void remote(DynamicPropertyRegistry registry) {
        registry.add("butiki.payments.jeko.base-url", REMOTE::baseUrl);
        registry.add("butiki.payments.commerce-url", REMOTE::baseUrl);
        registry.add("butiki.payments.payout-number.identity-url", REMOTE::baseUrl);
    }

    @LocalServerPort
    int port;

    @Autowired
    TestTokens.Issuer tokens;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ComplianceCheckJob job;

    @Autowired
    PayoutNumberJob numberJob;

    @Autowired
    AccountClosureStore closures;

    @Autowired
    AccountClosureJob closureJob;

    @Autowired
    MerchantKeys keys;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private UUID shopId;
    private String owner;
    private String businessId;

    @BeforeEach
    void stubs() {
        shopId = UUID.randomUUID();
        owner = tokens.owner(UUID.randomUUID(), shopId);
        businessId = "biz-" + shopId;
        shop("CI");
        REMOTE.stubFor(post(SP + "/business_onboarding")
                .willReturn(okJson("{\"business\":{\"id\":\"%s\",\"reference\":\"BIZ-1\"}}".formatted(businessId))));
        REMOTE.stubFor(post(SP + "/business_api_keys")
                .willReturn(okJson("{\"id\":\"id-marchand\",\"key\":\"valeur-marchande\"}")));
        REMOTE.stubFor(get("/partner_api/stores")
                .willReturn(okJson("[{\"id\":\"magasin-%s\",\"name\":\"Butiki\"}]".formatted(shopId))));
        REMOTE.stubFor(put(urlPathEqualTo(SP + "/business_links/" + businessId + "/fee_catalog"))
                .willReturn(okJson("{}")));
        REMOTE.stubFor(post(SUBSCRIPTIONS).willReturn(okJson("{\"id\":\"abo-1\",\"secret\":\"valeur-de-signature\"}")));
        REMOTE.stubFor(post(SP + "/compliance_verifications").willReturn(compliance("pending")));
        REMOTE.stubFor(get(SP + "/compliance_verifications/c-1").willReturn(compliance("pending")));
        REMOTE.stubFor(post("/partner_api/contacts").willReturn(okJson("{\"id\":\"contact-1\"}")));
    }

    @Test
    void merchantIsRegisteredVerifiedAndReady(CapturedOutput output) throws Exception {
        assertThat(body(call("GET", "", null, owner)).get("status").asString()).isEqualTo("NOT_STARTED");

        var opened = call("POST", "", form("+2250701020304"), owner);
        assertThat(opened.statusCode()).isEqualTo(200);
        assertThat(body(opened).get("status").asString()).isEqualTo("KYC_PENDING");
        assertThat(body(opened).get("complianceUrl").asString()).startsWith("https://business.jeko.africa/");
        assertThat(body(opened).get("payoutNumberMasked").asString()).isEqualTo("+225********04");
        assertThat(opened.body()).doesNotContain("valeur-marchande", "valeur-de-signature", businessId);
        assertThat(published()).containsExactly("PENDING");
        REMOTE.verify(postRequestedFor(urlEqualTo(SUBSCRIPTIONS))
                .withRequestBody(equalToJson("""
                {"merchantBusinessId":"%s","url":"https://api.butiki.ci/webhooks/jeko/%s","name":"Butiki"}""".formatted(businessId, shopId))));

        REMOTE.stubFor(get(SP + "/compliance_verifications/c-1").willReturn(compliance("succeeded")));
        due();
        job.checkPending();

        assertThat(body(call("GET", "", null, owner)).get("status").asString()).isEqualTo("READY");
        assertThat(published()).containsExactly("PENDING", "READY");
        REMOTE.verify(postRequestedFor(urlEqualTo("/partner_api/contacts"))
                .withHeader("X-API-KEY", equalTo("valeur-marchande"))
                .withRequestBody(equalToJson("""
                        {"name":"Chez Awa","paymentMethod":"wave","identifier":{"number":"+2250701020304"}}""")));

        var again = call("POST", "", form("+2250701020304"), owner);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(body(again).get("code").asString()).isEqualTo("payment-account.already-active");

        // Secrets et numéro chiffrés ; aucune donnée d'identité en base ni dans les journaux.
        String stored = jdbc.queryForObject("""
                select (select string_agg(to_jsonb(a)::text || encode(a.api_key_enc, 'escape')
                            || encode(a.webhook_secret_enc, 'escape')
                            || encode(a.payout_number_enc, 'escape'), '')
                        from payments.merchant_accounts a)
                    || (select string_agg(to_jsonb(c)::text, '') from payments.merchant_account_changes c)
                    || (select string_agg(to_jsonb(e)::text, '') from payments.outbox_events e)""", String.class);
        assertThat(stored)
                .doesNotContain(
                        "valeur-marchande", "valeur-de-signature", "+2250701020304", "Awa-Prénom", "1990-01-15");
        assertThat(output).doesNotContain("Awa-Prénom", "1990-01-15", "valeur-marchande", "+2250701020304");
        assertThatThrownBy(() -> jdbc.update("delete from payments.merchant_account_changes"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void aClosedShopCannotOpenItsAccountAgain() throws Exception {
        assertThat(call("POST", "", form("+2250701020304"), owner).statusCode()).isEqualTo(200);
        closures.request(shopId);

        for (String path : List.of("", "/compliance")) {
            var refused = call("POST", path, path.isEmpty() ? form("+2250701020305") : null, owner);
            assertThat(refused.statusCode()).isEqualTo(409);
            assertThat(body(refused).get("code").asString()).isEqualTo("payment-account.closed");
        }
        // La vérification en cours n'ouvre plus le compte.
        REMOTE.stubFor(get(SP + "/compliance_verifications/c-1").willReturn(compliance("succeeded")));
        due();
        job.checkPending();
        assertThat(body(call("GET", "", null, owner)).get("status").asString()).isEqualTo("KYC_PENDING");

        REMOTE.stubFor(get(urlPathEqualTo(SUBSCRIPTIONS)).willReturn(okJson("[]")));
        closureJob.processDue();

        assertThat(body(call("GET", "", null, owner)).get("status").asString()).isEqualTo("CLOSED");
        assertThat(published()).containsExactly("PENDING", "NONE");
        REMOTE.verify(0, postRequestedFor(urlEqualTo("/partner_api/contacts")));
    }

    @Test
    void interruptedSetupResumesWithoutASecondOnboarding() throws Exception {
        REMOTE.stubFor(put(urlPathEqualTo(SP + "/business_links/" + businessId + "/fee_catalog"))
                .willReturn(aResponse().withStatus(500)));

        var failed = call("POST", "", form("+2250701020304"), owner);
        assertThat(failed.statusCode()).isEqualTo(503);
        assertThat(body(failed).get("code").asString()).isEqualTo("payment-account.unavailable");
        assertThat(body(call("GET", "", null, owner)).get("status").asString()).isEqualTo("ONBOARDED");

        REMOTE.stubFor(put(urlPathEqualTo(SP + "/business_links/" + businessId + "/fee_catalog"))
                .willReturn(okJson("{}")));
        // Abonnement dont le secret n'a jamais été reçu : il est remplacé.
        REMOTE.stubFor(post(SUBSCRIPTIONS)
                .inScenario("abonnement")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(409))
                .willSetStateTo("supprimé"));
        REMOTE.stubFor(post(SUBSCRIPTIONS)
                .inScenario("abonnement")
                .whenScenarioStateIs("supprimé")
                .willReturn(okJson("{\"id\":\"abo-2\",\"secret\":\"nouvelle-signature\"}")));
        REMOTE.stubFor(get(urlPathEqualTo(SUBSCRIPTIONS)).willReturn(okJson("[{\"id\":\"abo-perdu\"}]")));
        REMOTE.stubFor(delete(urlPathEqualTo(SUBSCRIPTIONS + "/abo-perdu")).willReturn(okJson("{}")));

        var resumed = call("POST", "/compliance", null, owner);

        assertThat(resumed.statusCode()).isEqualTo(200);
        assertThat(body(resumed).get("status").asString()).isEqualTo("KYC_PENDING");
        REMOTE.verify(1, postRequestedFor(urlEqualTo(SP + "/business_onboarding")));
        REMOTE.verify(1, postRequestedFor(urlEqualTo(SP + "/business_api_keys")));
        REMOTE.verify(deleteRequestedFor(urlPathEqualTo(SUBSCRIPTIONS + "/abo-perdu")));
    }

    @Test
    void refusedVerificationGivesANewLinkAndNumberCanStillBeCorrected() throws Exception {
        call("POST", "", form("+2250701020304"), owner);
        REMOTE.stubFor(get(SP + "/compliance_verifications/c-1").willReturn(compliance("failed")));
        due();
        job.checkPending();
        assertThat(body(call("GET", "", null, owner)).get("status").asString()).isEqualTo("KYC_FAILED");

        identity();
        assertThat(call("POST", "/number-code", "{\"payoutNumber\":\"+2250705060708\"}", owner)
                        .statusCode())
                .isEqualTo(204);
        var again = call("POST", "", withCode(form("+2250705060708"), "123456"), owner);

        assertThat(body(again).get("status").asString()).isEqualTo("KYC_PENDING");
        assertThat(body(again).get("payoutNumberMasked").asString()).isEqualTo("+225********08");
        REMOTE.verify(2, postRequestedFor(urlEqualTo(SP + "/compliance_verifications")));
        assertThat(jdbc.queryForObject("""
                        select count(*) from payments.merchant_account_changes
                        where shop_id = ? and kind = 'PAYOUT_NUMBER'""", Integer.class, shopId)).isEqualTo(1);
    }

    @Test
    void readingTheAccountChecksAStaleVerification() throws Exception {
        call("POST", "", form("+2250701020304"), owner);
        REMOTE.stubFor(get(SP + "/compliance_verifications/c-1").willReturn(compliance("submitted")));
        jdbc.update(
                "update payments.merchant_accounts set last_checked_at = now() - interval '1 minute' where shop_id = ?",
                shopId);

        assertThat(body(call("GET", "", null, owner)).get("status").asString()).isEqualTo("KYC_SUBMITTED");
        REMOTE.verify(getRequestedFor(urlEqualTo(SP + "/compliance_verifications/c-1")));
    }

    @Test
    void existingJekoAccountIsRefused() throws Exception {
        REMOTE.stubFor(post(SP + "/business_onboarding")
                .willReturn(aResponse()
                        .withStatus(409)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"phone_already_in_use\"}")));

        var refused = call("POST", "", form("+2250701020304"), owner);

        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(body(refused).get("code").asString()).isEqualTo("payment-account.jeko-account-exists");
        assertThat(published()).isEmpty();
        assertThat(body(call("POST", "/compliance", null, owner)).get("code").asString())
                .isEqualTo("payment-account.incomplete");
    }

    @Test
    void onlyTheOwnerOfTheShopHasAccess() throws Exception {
        String staff = tokens.staff(UUID.randomUUID(), shopId);
        String stranger = tokens.owner(UUID.randomUUID(), UUID.randomUUID());

        for (String token : List.of(staff, stranger)) {
            assertThat(call("GET", "", null, token).statusCode()).isEqualTo(403);
            assertThat(call("GET", "/options", null, token).statusCode()).isEqualTo(403);
            assertThat(call("POST", "", form("+2250701020304"), token).statusCode())
                    .isEqualTo(403);
            assertThat(call("POST", "/compliance", null, token).statusCode()).isEqualTo(403);
        }
        assertThat(call("GET", "", null, null).statusCode()).isEqualTo(401);
    }

    @Test
    void invalidFormsAreRefusedWithoutRepeatingTheirValues(CapturedOutput output) throws Exception {
        var invalid = call("POST", "", form("0701").replace("1990-01-15", "15/01/1990"), owner);
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(body(invalid).get("fields").toString()).contains("payoutNumber", "owner.birthDate");
        assertThat(invalid.body()).doesNotContain("15/01/1990");

        var empty = call("POST", "", "{}", owner);
        assertThat(body(empty).get("fields").toString()).contains("owner", "business");

        var unreadable = call("POST", "", "{\"owner\": \"Awa-Prénom\"}", owner);
        assertThat(unreadable.statusCode()).isEqualTo(400);
        assertThat(output).doesNotContain("15/01/1990", "Awa-Prénom");
    }

    @Test
    void countryMustBeOpen() throws Exception {
        shop("SN");

        var refused = call("POST", "", form("+221771234567"), owner);
        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(body(refused).get("code").asString()).isEqualTo("payment-account.country-unavailable");
        assertThat(call("GET", "/options", null, owner).statusCode()).isEqualTo(409);
    }

    @Test
    void formListsComeFromJeko() throws Exception {
        REMOTE.stubFor(get(SP + "/locations").willReturn(okJson("""
                [{"id":"abidjan","name":"Abidjan","municipalities":[{"id":"cocody","name":"Cocody"}]}]""")));
        REMOTE.stubFor(get(SP + "/activities").willReturn(okJson("""
                [{"id":"retail","name":"Commerce","activities":[{"id":"clothing","name":"Vêtements"}]}]""")));

        JsonNode options = body(call("GET", "/options", null, owner));
        call("GET", "/options", null, owner);

        assertThat(options.at("/cities/0/municipalities/0/id").asString()).isEqualTo("cocody");
        assertThat(options.at("/categories/0/activities/0/id").asString()).isEqualTo("clothing");
        REMOTE.verify(1, getRequestedFor(urlEqualTo(SP + "/locations")));
    }

    @Test
    void replacingTheNumberBeforeActivationNeedsARecentSignInAndTheCodeSentToIt() throws Exception {
        call("POST", "", form("+2250701020304"), owner);
        identity();
        String other = "+2250705060708";
        String codeRequest = "{\"payoutNumber\":\"" + other + "\"}";
        String old =
                tokens.ownerSignedInAt(UUID.randomUUID(), shopId, Instant.now().minusSeconds(660));

        for (var refused : List.of(
                call("POST", "", withCode(form(other), "123456"), old),
                call("POST", "/number-code", codeRequest, old))) {
            assertThat(refused.statusCode()).isEqualTo(403);
            assertThat(body(refused).get("code").asString()).isEqualTo("auth.reauthentication-required");
        }
        var withoutCode = call("POST", "", form(other), owner);
        assertThat(withoutCode.statusCode()).isEqualTo(409);
        assertThat(body(withoutCode).get("code").asString()).isEqualTo("payment-account.number-code-required");

        REMOTE.stubFor(post(internal("/code/verify"))
                .willReturn(aResponse()
                        .withStatus(400)
                        .withHeader("Content-Type", "application/problem+json")
                        .withBody("{\"code\":\"otp.invalid\"}")));
        var wrongCode = call("POST", "", withCode(form(other), "000000"), owner);
        assertThat(body(wrongCode).get("code").asString()).isEqualTo("otp.invalid");
        assertThat(body(call("GET", "", null, owner)).get("payoutNumberMasked").asString())
                .isEqualTo("+225********04");

        identity();
        assertThat(call("POST", "/number-code", codeRequest, owner).statusCode())
                .isEqualTo(204);
        REMOTE.verify(postRequestedFor(urlEqualTo(internal("/code")))
                .withRequestBody(equalToJson("{\"phone\":\"" + other + "\"}")));
        var accepted = call("POST", "", withCode(form(other), "123456"), owner);
        assertThat(accepted.statusCode()).isEqualTo(200);
        assertThat(body(accepted).get("payoutNumberMasked").asString()).isEqualTo("+225********08");
    }

    @Test
    void newPayoutNumberIsHeldThenApplied() throws Exception {
        ready();
        identity();

        var requested = call("POST", "/payout-number", "{\"payoutNumber\":\"+2250705060708\"}", owner);
        assertThat(requested.statusCode()).isEqualTo(200);
        assertThat(body(requested).get("pendingNumberMasked").asString()).isEqualTo("+225********08");

        var confirmed = call("POST", "/payout-number/confirm", "{\"code\":\"123456\"}", owner);
        assertThat(confirmed.statusCode()).isEqualTo(200);
        assertThat(body(confirmed).get("effectiveAt").asString()).isNotBlank();
        assertThat(keys.find(shopId).orElseThrow().payoutsHoldUntil()).isAfter(Instant.now());

        var again = call("POST", "/payout-number", "{\"payoutNumber\":\"+2250709090909\"}", owner);
        assertThat(body(again).get("code").asString()).isEqualTo("payment-account.number-changed-recently");

        REMOTE.stubFor(post("/partner_api/contacts").willReturn(okJson("{\"id\":\"contact-2\"}")));
        jdbc.update("update payments.payout_number_changes set effective_at = now() where shop_id = ?", shopId);
        numberJob.applyDue();

        assertThat(keys.find(shopId).orElseThrow()).satisfies(merchant -> {
            assertThat(merchant.payoutContactId()).isEqualTo("contact-2");
            assertThat(merchant.payoutsHoldUntil()).isNull();
        });
        assertThat(body(call("GET", "", null, owner)).get("payoutNumberMasked").asString())
                .isEqualTo("+225********08");
        assertThat(jdbc.queryForList("""
                        select kind from payments.merchant_account_changes
                        where shop_id = ? and kind <> 'STATUS' order by position""", String.class, shopId))
                .containsExactly("PAYOUT_NUMBER_REQUESTED", "PAYOUT_NUMBER");
    }

    @Test
    void cancelLinkLiftsTheHoldWithoutSigningIn() throws Exception {
        ready();
        identity();
        call("POST", "/payout-number", "{\"payoutNumber\":\"+2250705060708\"}", owner);
        call("POST", "/payout-number/confirm", "{\"code\":\"123456\"}", owner);
        String notice = REMOTE.findAll(postRequestedFor(urlEqualTo(internal("/notice"))))
                .getFirst()
                .getBodyAsString();
        String url = json.readTree(notice).get("cancelUrl").asString();
        String token = url.substring(url.indexOf('#') + 1);

        assertThat(cancelByLink(token)).isEqualTo(204);
        assertThat(cancelByLink(token)).isEqualTo(204);
        assertThat(cancelByLink("inconnu")).isEqualTo(404);
        assertThat(keys.find(shopId).orElseThrow().payoutsHoldUntil()).isNull();
        assertThat(body(call("GET", "", null, owner)).get("payoutNumberMasked").asString())
                .isEqualTo("+225********04");

        var again = call("POST", "/payout-number", "{\"payoutNumber\":\"+2250709090909\"}", owner);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(body(again).get("code").asString()).isEqualTo("payment-account.number-changed-recently");
    }

    @Test
    void changeCancelledByTheOwnerDoesNotCountInTheWeeklyLimit() throws Exception {
        ready();
        identity();
        String body = "{\"payoutNumber\":\"+2250705060708\"}";
        call("POST", "/payout-number", body, owner);
        call("POST", "/payout-number/confirm", "{\"code\":\"123456\"}", owner);

        assertThat(call("DELETE", "/payout-number", null, owner).statusCode()).isEqualTo(204);

        assertThat(call("POST", "/payout-number", body, owner).statusCode()).isEqualTo(200);
    }

    @Test
    void numberChangeNeedsARecentSignInOfTheOwner() throws Exception {
        ready();
        String old =
                tokens.ownerSignedInAt(UUID.randomUUID(), shopId, Instant.now().minusSeconds(660));
        String body = "{\"payoutNumber\":\"+2250705060708\"}";

        var refused = call("POST", "/payout-number", body, old);
        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(body(refused).get("code").asString()).isEqualTo("auth.reauthentication-required");
        assertThat(call("POST", "/payout-number", body, tokens.staff(UUID.randomUUID(), shopId))
                        .statusCode())
                .isEqualTo(403);
    }

    private void ready() throws Exception {
        REMOTE.stubFor(post(SP + "/compliance_verifications").willReturn(compliance("succeeded")));
        assertThat(body(call("POST", "", form("+2250701020304"), owner))
                        .get("status")
                        .asString())
                .isEqualTo("READY");
    }

    private void identity() {
        for (String path : List.of("/code", "/code/verify", "/notice")) {
            REMOTE.stubFor(post(internal(path)).willReturn(aResponse().withStatus(204)));
        }
    }

    private String internal(String path) {
        return "/internal/shops/" + shopId + "/payout-number" + path;
    }

    private int cancelByLink(String token) throws Exception {
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/payments/public/payout-number/cancel"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"token\":\"" + token + "\"}"))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private void shop(String country) {
        REMOTE.stubFor(get("/shops/" + shopId)
                .willReturn(
                        okJson("{\"slug\":\"chez-awa\",\"country\":\"%s\",\"name\":\"Chez Awa\"}".formatted(country))));
    }

    private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder compliance(String status) {
        return okJson("""
                {"id":"c-1","type":"kyc","status":"%s","url":"https://business.jeko.africa/c-1"}""".formatted(status));
    }

    private void due() {
        jdbc.update("update payments.merchant_accounts set next_check_at = now() where shop_id = ?", shopId);
    }

    private List<String> published() {
        return jdbc.queryForList("""
                select payload ->> 'status' from payments.outbox_events
                where shop_id = ? and type = 'payments.account.changed' order by occurred_at""", String.class, shopId);
    }

    private static String withCode(String form, String code) {
        return form.replaceFirst("\\{", "{\"payoutNumberCode\":\"" + code + "\",");
    }

    private static String form(String payoutNumber) {
        return """
                {"payoutNumber":"%s",
                 "owner":{"phone":"+2250700000000","firstName":"Awa-Prénom","lastName":"Koné","sex":"F",
                   "birthDate":"1990-01-15","birthPlace":"Abidjan","nationality":"CIV","countryOfResidence":"CIV",
                   "city":"Abidjan","municipality":"Cocody","address":"Rue des Jardins"},
                 "business":{"name":"Chez Awa","category":"retail","categoryActivity":"clothing",
                   "address":"Rue des Jardins","city":"abidjan","municipality":"cocody",
                   "estimatedRevenueLow":1000000,"estimatedRevenueHigh":2000000}}""".formatted(payoutNumber);
    }

    private HttpResponse<String> call(String method, String path, String body, String token) throws Exception {
        var request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/shops/" + shopId + "/payment-account" + path))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }
}
