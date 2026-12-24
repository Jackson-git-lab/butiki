package ci.butiki.payments.jeko;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/** Le client contre un faux serveur, avec les formats de la documentation de Jèko. */
class HttpJekoTest {

    @RegisterExtension
    static final WireMockExtension JEKO = WireMockExtension.newInstance().build();

    private static final MerchantKey KEY =
            new MerchantKey(new ApiCredentials("id-marchand", "cle-marchand"), "magasin-1");
    private static final String PAYMENTS = "/partner_api/payment_requests";
    private static final String TRANSFERS = "/partner_api/transfers";
    private static final String SP = "/partner_api/service_providers";

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));
    private final HttpJeko jeko = client(JEKO.baseUrl(), Duration.ofSeconds(5), 100_000);

    private HttpJeko client(String url, Duration readTimeout, int limit) {
        var properties = new JekoProperties(
                URI.create(url),
                true,
                "id-societe",
                "cle-societe",
                "Butiki",
                List.of("jeko.africa"),
                Duration.ofSeconds(2),
                readTimeout,
                3,
                Duration.ofMillis(1),
                Duration.ofSeconds(2),
                Duration.ofMinutes(15),
                limit,
                limit,
                1,
                Duration.ofMillis(1));
        return (HttpJeko) new JekoConfiguration().jeko(properties, clock, meters);
    }

    private static NewPaymentRequest payment() {
        return new NewPaymentRequest(
                "P-reference-1",
                new Money(10_411, "XOF"),
                PaymentMethod.WAVE,
                URI.create("https://boutique.example/ok"),
                URI.create("https://boutique.example/erreur"));
    }

    private static NewTransfer transfer() {
        return new NewTransfer("V-reference-1", "contact-1", new Money(10_000, "XOF"), "Commande 12");
    }

    private static final String PENDING_PAYMENT = """
            {"id":"pr-1","storeId":"magasin-1","reference":"P-reference-1","type":"redirect","paymentMethod":"wave",
             "status":"pending","redirectUrl":"https://pay.jeko.africa/pay_request/pr/pr-1","errorReason":null}""";

    @Test
    void createsAPaymentRequestInHundredthsWithTheMerchantKey() {
        JEKO.stubFor(post(PAYMENTS).willReturn(okJson(PENDING_PAYMENT)));

        PaymentRequest created = jeko.createPaymentRequest(KEY, payment());

        assertThat(created.status()).isEqualTo(OperationStatus.PENDING);
        assertThat(created.redirectUrl()).hasHost("pay.jeko.africa");
        assertThat(created.transaction()).isNull();
        JEKO.verify(postRequestedFor(urlEqualTo(PAYMENTS))
                .withHeader("X-API-KEY-ID", equalTo("id-marchand"))
                .withHeader("X-API-KEY", equalTo("cle-marchand"))
                .withRequestBody(equalToJson("""
                        {"storeId":"magasin-1","amountCents":1041100,"currency":"XOF","reference":"P-reference-1",
                         "paymentDetails":{"type":"redirect","data":{"paymentMethod":"wave",
                           "successUrl":"https://boutique.example/ok",
                           "errorUrl":"https://boutique.example/erreur"}}}""")));
        assertThat(meters.get("butiki.jeko.requests")
                        .tag("operation", "payment-create")
                        .counter()
                        .count())
                .isEqualTo(1);
    }

    @Test
    void readsTheTransactionAndRoundsFeesUp() {
        JEKO.stubFor(get(PAYMENTS + "/pr-1").willReturn(okJson("""
                {"id":"pr-1","reference":"P-reference-1","status":"success","paymentMethod":"wave",
                 "transaction":{"id":"t-1","amount":{"amount":1041100,"currency":"XOF"},
                   "fees":{"amount":26027,"currency":"XOF"},"status":"success",
                   "counterpartIdentifier":"+2250700000000","executedAt":"2026-12-12 10:00:00"}}""")));

        Transaction transaction = jeko.paymentRequest(KEY, "pr-1").transaction();

        assertThat(transaction.amount()).isEqualTo(new Money(10_411, "XOF"));
        assertThat(transaction.fees()).isEqualTo(new Money(261, "XOF"));
        assertThat(transaction.toString()).doesNotContain("+225");
    }

    @Test
    void anAmountThatDoesNotFallOnAMinorUnitIsNotAccepted() {
        JEKO.stubFor(get(PAYMENTS + "/pr-1").willReturn(okJson("""
                {"id":"pr-1","status":"success","transaction":{"id":"t-1","status":"success",
                 "amount":{"amount":1041150,"currency":"XOF"},"fees":{"amount":0,"currency":"XOF"}}}""")));

        JekoException e = catchThrowableOfType(JekoException.class, () -> jeko.paymentRequest(KEY, "pr-1"));

        assertThat(e.errorId()).isEqualTo("inexact-amount");
        assertThat(HttpJeko.toCents(new Money(1_250, "GMD"))).isEqualTo(1_250);
    }

    @Test
    void aReadIsRetriedAfterAServerError() {
        JEKO.stubFor(get(PAYMENTS + "/pr-1")
                .inScenario("panne")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(500))
                .willSetStateTo("rétabli"));
        JEKO.stubFor(get(PAYMENTS + "/pr-1")
                .inScenario("panne")
                .whenScenarioStateIs("rétabli")
                .willReturn(okJson(PENDING_PAYMENT)));

        assertThat(jeko.paymentRequest(KEY, "pr-1").id()).isEqualTo("pr-1");
        JEKO.verify(2, getRequestedFor(urlEqualTo(PAYMENTS + "/pr-1")));
    }

    @Test
    void aWriteIsNotRetriedWhenItMayHaveBeenProcessed() {
        JEKO.stubFor(post(PAYMENTS).willReturn(aResponse().withStatus(500)));

        JekoException e = catchThrowableOfType(JekoException.class, () -> jeko.createPaymentRequest(KEY, payment()));

        assertThat(e.outcome()).isEqualTo(JekoException.Outcome.UNKNOWN);
        JEKO.verify(1, postRequestedFor(urlEqualTo(PAYMENTS)));
    }

    @Test
    void aCutConnectionOrASlowAnswerLeavesTheWriteUnknown() {
        JEKO.stubFor(post(TRANSFERS).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        JEKO.stubFor(post(PAYMENTS).willReturn(okJson(PENDING_PAYMENT).withFixedDelay(2_000)));
        HttpJeko impatient = client(JEKO.baseUrl(), Duration.ofMillis(300), 100_000);

        JekoException cut = catchThrowableOfType(JekoException.class, () -> jeko.createTransfer(KEY, transfer()));
        JekoException slow =
                catchThrowableOfType(JekoException.class, () -> impatient.createPaymentRequest(KEY, payment()));

        assertThat(cut.outcome()).isEqualTo(JekoException.Outcome.UNKNOWN);
        assertThat(slow.outcome()).isEqualTo(JekoException.Outcome.UNKNOWN);
        JEKO.verify(1, postRequestedFor(urlEqualTo(PAYMENTS)));
    }

    @Test
    void aRefusedConnectionMeansNothingWasSent() {
        HttpJeko nowhere = client("http://localhost:1", Duration.ofSeconds(1), 100_000);

        JekoException e = catchThrowableOfType(JekoException.class, () -> nowhere.createTransfer(KEY, transfer()));

        assertThat(e.outcome()).isEqualTo(JekoException.Outcome.NOT_SENT);
        assertThat(meters.get("butiki.jeko.requests")
                        .tag("outcome", "not_sent")
                        .counter()
                        .count())
                .isEqualTo(3);
    }

    @Test
    void aShortRetryAfterIsHonoredForAWrite() {
        JEKO.stubFor(post(PAYMENTS)
                .inScenario("occupé")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(503).withHeader("Retry-After", "0"))
                .willSetStateTo("libre"));
        JEKO.stubFor(
                post(PAYMENTS).inScenario("occupé").whenScenarioStateIs("libre").willReturn(okJson(PENDING_PAYMENT)));

        assertThat(jeko.createPaymentRequest(KEY, payment()).id()).isEqualTo("pr-1");
        JEKO.verify(2, postRequestedFor(urlEqualTo(PAYMENTS)));
    }

    @Test
    void afterA429NothingIsSentForFifteenMinutes() {
        JEKO.stubFor(get(PAYMENTS + "/pr-1").willReturn(aResponse().withStatus(429)));

        JekoException first = catchThrowableOfType(JekoException.class, () -> jeko.paymentRequest(KEY, "pr-1"));
        clock.advance(Duration.ofMinutes(14));
        JekoException second = catchThrowableOfType(JekoException.class, () -> jeko.paymentRequest(KEY, "pr-1"));

        assertThat(first.status()).isEqualTo(429);
        assertThat(second.errorId()).isEqualTo("rate-limit-block");
        JEKO.verify(1, getRequestedFor(urlEqualTo(PAYMENTS + "/pr-1")));

        clock.advance(Duration.ofMinutes(2));
        JEKO.stubFor(get(PAYMENTS + "/pr-1").willReturn(okJson(PENDING_PAYMENT)));
        assertThat(jeko.paymentRequest(KEY, "pr-1").id()).isEqualTo("pr-1");
    }

    @Test
    void theLocalLimiterStopsCallsBeforeJekoDoes() {
        JEKO.stubFor(get(PAYMENTS + "/pr-1").willReturn(okJson(PENDING_PAYMENT)));
        // 11 par minute : une seule place par fenêtre de six secondes.
        HttpJeko limited = client(JEKO.baseUrl(), Duration.ofSeconds(5), 11);

        limited.paymentRequest(KEY, "pr-1");
        JekoException e = catchThrowableOfType(JekoException.class, () -> limited.paymentRequest(KEY, "pr-1"));

        assertThat(e.errorId()).isEqualTo("rate-limited");
        JEKO.verify(1, getRequestedFor(urlEqualTo(PAYMENTS + "/pr-1")));
    }

    @Test
    void theCircuitOpensAfterRepeatedFailuresButNotAfterRefusals() {
        JEKO.stubFor(post(TRANSFERS).willReturn(aResponse().withStatus(500)));
        JEKO.stubFor(post(PAYMENTS).willReturn(aResponse().withStatus(422)));

        for (int i = 0; i < 25; i++) {
            catchThrowableOfType(JekoException.class, () -> jeko.createTransfer(KEY, transfer()));
            catchThrowableOfType(JekoException.class, () -> jeko.createPaymentRequest(KEY, payment()));
        }

        JEKO.verify(20, postRequestedFor(urlEqualTo(TRANSFERS)));
        JEKO.verify(25, postRequestedFor(urlEqualTo(PAYMENTS)));
    }

    @Test
    void anErrorKeepsTheCodeOfJekoButNeverTheBody() {
        JEKO.stubFor(post(TRANSFERS)
                .willReturn(aResponse()
                        .withStatus(400)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"insufficient_balance\",\"message\":\"+2250700000000 cle-marchand\"}")));

        JekoException e = catchThrowableOfType(JekoException.class, () -> jeko.createTransfer(KEY, transfer()));

        assertThat(e.outcome()).isEqualTo(JekoException.Outcome.REJECTED);
        assertThat(e.errorId()).isEqualTo("insufficient_balance");
        assertThat(e).hasMessageNotContaining("+225").hasNoCause();
        assertThat(KEY.toString()).doesNotContain("cle-marchand", "id-marchand");
    }

    @Test
    void createsATransferAndReportsAReferenceAlreadyUsed() {
        JEKO.stubFor(post(TRANSFERS).willReturn(okJson("""
                {"id":"wth-1","storeId":"magasin-1","contactId":"contact-1","amount":{"amount":1000000,"currency":"XOF"},
                 "fees":{"amount":15000,"currency":"XOF"},"status":"pending","reference":"V-reference-1"}""")));

        Transfer created = jeko.createTransfer(KEY, transfer());

        assertThat(created.status()).isEqualTo(OperationStatus.PENDING);
        assertThat(created.fees()).isEqualTo(new Money(150, "XOF"));
        JEKO.verify(postRequestedFor(urlEqualTo(TRANSFERS)).withRequestBody(equalToJson("""
                {"storeId":"magasin-1","contactId":"contact-1","amountCents":1000000,"currency":"XOF",
                 "description":"Commande 12","reference":"V-reference-1"}""")));

        JEKO.stubFor(post(TRANSFERS).willReturn(aResponse().withStatus(409)));
        assertThat(catchThrowableOfType(
                        TransferAlreadyExistsException.class, () -> jeko.createTransfer(KEY, transfer())))
                .isNotNull();
    }

    @Test
    void readsATransferByItsIdentifier() {
        JEKO.stubFor(get(TRANSFERS + "/wth-1").willReturn(okJson("""
                {"id":"wth-1","amount":{"amount":1000000,"currency":"XOF"},"fees":{"amount":15000,"currency":"XOF"},
                 "status":"success","reference":"V-reference-1"}""")));

        Transfer read = jeko.transfer(KEY, "wth-1");

        assertThat(read.status()).isEqualTo(OperationStatus.SUCCESS);
        assertThat(read.reference()).isEqualTo("V-reference-1");
        assertThat(read.amount()).isEqualTo(new Money(10_000, "XOF"));
    }

    @Test
    void findsATransferByItsReferenceAcrossPages() {
        JEKO.stubFor(get(urlPathEqualTo("/partner_api/transactions"))
                .withQueryParam("page", equalTo("1"))
                .willReturn(okJson("""
                        {"total":2,"perPage":1,"currentPage":1,"data":[{"id":"t-1","type":"payment",
                         "status":"success","reference":"V-reference-1"}]}""")));
        JEKO.stubFor(get(urlPathEqualTo("/partner_api/transactions"))
                .withQueryParam("page", equalTo("2"))
                .willReturn(okJson("""
                        {"total":2,"perPage":1,"currentPage":2,"data":[{"id":"t-2","type":"transfer",
                         "status":"success","reference":"V-reference-1",
                         "amount":{"amount":1000000,"currency":"XOF"},"fees":{"amount":15000,"currency":"XOF"}}]}""")));

        assertThat(jeko.findTransfer(KEY, "V-reference-1", LocalDate.parse("2026-12-01")))
                .hasValueSatisfying(t -> assertThat(t.id()).isEqualTo("t-2"));
        assertThat(jeko.findTransfer(KEY, "V-inconnue", LocalDate.parse("2026-12-01")))
                .isEmpty();
        JEKO.verify(getRequestedFor(urlPathEqualTo("/partner_api/transactions"))
                .withQueryParam("storeId", equalTo("magasin-1"))
                .withQueryParam("startDate", equalTo("2026-11-30")));
    }

    @Test
    void neverSaysAbsentWhenTheListWasNotReadToTheEnd() {
        JEKO.stubFor(get(urlPathEqualTo("/partner_api/transactions")).willReturn(okJson("""
                {"total":5000,"perPage":100,"currentPage":1,"data":[{"id":"t-1","type":"payment","status":"success"}]}""")));

        JekoException e = catchThrowableOfType(
                JekoException.class, () -> jeko.findTransfer(KEY, "V-reference-1", LocalDate.parse("2026-12-01")));

        assertThat(e.errorId()).isEqualTo("too-many-transactions");
    }

    @Test
    void neverSaysAbsentWhenTheListContradictsItself() {
        for (String page : List.of("{\"total\":3,\"perPage\":100,\"data\":[]}", "{\"perPage\":100,\"data\":[]}")) {
            JEKO.stubFor(get(urlPathEqualTo("/partner_api/transactions")).willReturn(okJson(page)));

            assertThat(catchThrowableOfType(
                            JekoException.class,
                            () -> jeko.findTransfer(KEY, "V-reference-1", LocalDate.parse("2026-12-01"))))
                    .as(page)
                    .isNotNull();
        }
    }

    @Test
    void readsTheWholeStatementOfAStore() {
        JEKO.stubFor(get(urlPathEqualTo("/partner_api/transactions")).willReturn(okJson("""
                {"total":2,"perPage":100,"currentPage":1,"data":[
                 {"id":"t-1","type":"payment","status":"success","createdAt":"2026-12-01T10:00:00Z",
                  "amount":{"amount":1041100,"currency":"XOF"}},
                 {"id":"t-2","type":"autre","status":"nouveau"}]}""")));

        assertThat(jeko.statement(KEY, LocalDate.parse("2026-12-01")))
                .singleElement()
                .satisfies(line -> {
                    assertThat(line.amount()).isEqualTo(new Money(10411, "XOF"));
                    assertThat(line.createdAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
                });
    }

    @Test
    void registersAMerchantWithTheCompanyKey() {
        JEKO.stubFor(post(SP + "/business_onboarding").willReturn(okJson("""
                {"business":{"id":"biz-1","name":"Chez Awa","reference":"BIZ-1"},"serviceProviderMemberId":"m-1"}""")));
        JEKO.stubFor(post(SP + "/business_api_keys").willReturn(okJson("""
                {"id":"key-1","name":"Butiki","businessId":"biz-1","key":"valeur-marchande"}""")));
        JEKO.stubFor(put(SP + "/business_links/biz-1/fee_catalog").willReturn(okJson("{}")));
        JEKO.stubFor(get("/partner_api/stores").willReturn(okJson("[{\"id\":\"magasin-1\",\"name\":\"Butiki\"}]")));

        assertThat(jeko.onboard(onboarding()).id()).isEqualTo("biz-1");
        ApiKey key = jeko.createPlatformKey("biz-1");
        jeko.assignFeeCatalog("biz-1", "catalogue-1");

        assertThat(key.credentials().keyId()).isEqualTo("key-1");
        assertThat(key.toString()).doesNotContain("valeur-marchande");
        assertThat(jeko.stores(key.credentials())).extracting(Store::id).containsExactly("magasin-1");
        assertThat(onboarding().toString()).doesNotContain("Awa", "+225");
        JEKO.verify(postRequestedFor(urlEqualTo(SP + "/business_onboarding"))
                .withHeader("X-API-KEY", equalTo("cle-societe"))
                .withRequestBody(equalToJson("""
                        {"owner":{"birthDate":"1990-01-15","phone":"+2250700000000"}}""", true, true)));
        JEKO.verify(putRequestedFor(urlEqualTo(SP + "/business_links/biz-1/fee_catalog"))
                .withRequestBody(equalToJson("{\"feeCatalogId\":\"catalogue-1\"}")));
    }

    @Test
    void anAlreadyUsedPhoneIsReportedAsSuch() {
        JEKO.stubFor(post(SP + "/business_onboarding")
                .willReturn(aResponse()
                        .withStatus(409)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"phone_already_in_use\"}")));

        assertThat(catchThrowableOfType(PhoneAlreadyInUseException.class, () -> jeko.onboard(onboarding())))
                .isNotNull();
    }

    @Test
    void startsAndReadsAComplianceVerification() {
        String body = """
                {"id":"c-1","type":"kyc","status":"%s","merchantBusinessId":"biz-1",
                 "url":"https://business.jeko.africa/compliance-verifications/c-1"}""";
        JEKO.stubFor(post(SP + "/compliance_verifications").willReturn(okJson(body.formatted("pending"))));
        JEKO.stubFor(get(SP + "/compliance_verifications/c-1").willReturn(okJson(body.formatted("succeeded"))));

        Compliance started =
                jeko.startCompliance("biz-1", ComplianceType.KYC, URI.create("https://pro.example/retour"));

        assertThat(started.status()).isEqualTo(ComplianceStatus.PENDING);
        assertThat(jeko.compliance("c-1").status()).isEqualTo(ComplianceStatus.SUCCEEDED);
    }

    @Test
    void subscribesToTheWebhooksOfAMerchantAndReceivesItsSecretOnce() {
        JEKO.stubFor(post(SP + "/business_webhook_subscriptions").willReturn(okJson("""
                {"id":"abo-1","url":"https://api.example/webhooks/jeko","secret":"valeur-de-signature"}""")));

        WebhookSubscription subscription =
                jeko.subscribeWebhooks("biz-1", URI.create("https://api.example/webhooks/jeko"));

        assertThat(subscription.secret()).isEqualTo("valeur-de-signature");
        assertThat(subscription.toString()).doesNotContain("valeur-de-signature");
        JEKO.verify(postRequestedFor(urlEqualTo(SP + "/business_webhook_subscriptions"))
                .withHeader("X-API-KEY", equalTo("cle-societe"))
                .withRequestBody(equalToJson("""
                        {"merchantBusinessId":"biz-1","url":"https://api.example/webhooks/jeko","name":"Butiki"}""")));
    }

    @Test
    void aPaymentReferenceAlreadyUsedIsReportedFromTheStatusAlone() {
        JEKO.stubFor(post(PAYMENTS).willReturn(aResponse().withStatus(409)));

        assertThat(catchThrowableOfType(
                        PaymentRequestAlreadyExistsException.class, () -> jeko.createPaymentRequest(KEY, payment())))
                .isNotNull();
    }

    @Test
    void createsAContact() {
        JEKO.stubFor(post("/partner_api/contacts").willReturn(okJson("""
                {"id":"contact-1","name":"Awa","paymentMethod":"wave","identifier":{"number":"+2250700000000"}}""")));

        Contact contact = jeko.createContact(KEY, new NewContact("Awa", PaymentMethod.WAVE, "+2250700000000"));

        assertThat(contact.id()).isEqualTo("contact-1");
    }

    private static BusinessOnboarding onboarding() {
        return new BusinessOnboarding(
                new BusinessOnboarding.Owner(
                        "+2250700000000",
                        "Awa",
                        "Koné",
                        "F",
                        LocalDate.parse("1990-01-15"),
                        "Abidjan",
                        "CIV",
                        "CIV",
                        "Abidjan",
                        "Cocody",
                        "Rue 1"),
                new BusinessOnboarding.Activity(
                        "Chez Awa", "retail", "clothing", "Rue 1", "abidjan", "cocody", 100, 200));
    }

    private static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
