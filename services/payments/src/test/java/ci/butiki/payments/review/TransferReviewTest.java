package ci.butiki.payments.review;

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

import ci.butiki.payments.TestTokens;
import ci.butiki.payments.TestcontainersConfiguration;
import ci.butiki.payments.account.PlatformAccounts;
import ci.butiki.payments.jeko.JekoMerchant;
import ci.butiki.payments.secrets.SecretCipher;
import ci.butiki.payments.webhook.JekoEventHandler;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Décisions de l'équipe sur les transferts au sort incertain, contre un faux Jèko et PostgreSQL réel. La règle d'argent :
 * jamais deux transferts pour la même somme, et une alerte si les faits contredisent une décision.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "butiki.payments.jeko.simulator=true",
            "butiki.payments.jeko.max-attempts=1",
            "butiki.payments.jeko.read-timeout=30s",
            // Bien plus d'appels qu'en production sur une minute.
            "butiki.payments.jeko.requests-per-minute=100000",
            "butiki.payments.jeko.requests-per-five-minutes=100000",
            "butiki.payments.platform.SN.currency=XOF",
            "butiki.payments.platform.SN.api-key-id=id-butiki-sn",
            "butiki.payments.platform.SN.api-key=cle-butiki-sn",
            "butiki.payments.platform.SN.store-id=magasin-butiki-sn",
            "butiki.payments.platform.SN.webhook-secret=secret-butiki-sn",
            "butiki.payments.platform.SN.payout-number=+221770000099",
            "butiki.payments.platform.SN.max-collection-rate-bps=150",
            "butiki.payments.platform.SN.max-payout-rate-bps=150",
            // Les envois suivent seuls une relance.
            "butiki.payments.payout.poll-delay=100ms",
            "butiki.payments.refund.poll-delay=100ms",
            "butiki.payments.platform-payout.poll-delay=100ms",
            "butiki.payments.platform-payout.plan-delay=1h",
            "butiki.payments.webhook.poll-delay=100ms"
        })
@Import({TestcontainersConfiguration.class, TestTokens.class})
// Ses tâches planifiées ne doivent pas prendre les lignes des autres tests.
@DirtiesContext
class TransferReviewTest {

    private static final String TRANSFERS = "/partner_api/transfers";
    private static final String TRANSACTIONS = "/partner_api/transactions";
    private static final String REASON = "Vu avec le support de Jèko";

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
    List<JekoEventHandler> handlers;

    @Autowired
    MeterRegistry metrics;

    @Autowired
    JekoMerchant jeko;

    @Autowired
    TestTokens.Issuer issuer;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    private UUID shopId;
    private UUID paymentId;
    private UUID id;
    private UUID admin;
    private String reference;

    @BeforeEach
    void shop() {
        jdbc.update("update payments.payouts set next_attempt_at = null");
        jdbc.update("update payments.refunds set next_attempt_at = null");
        jdbc.update("update payments.platform_payouts set next_attempt_at = null");
        jdbc.update("delete from payments.platform_accounts where country = 'SN'");
        JEKO.resetAll();
        closeCircuits();
        shopId = UUID.randomUUID();
        paymentId = UUID.randomUUID();
        id = UUID.randomUUID();
        admin = UUID.randomUUID();
        reference = "T" + id.toString().replace("-", "");
        var keyId = cipher.encrypt("id-marchand", shopId, "api_key_id_enc");
        var key = cipher.encrypt("valeur-marchande", shopId, "api_key_enc");
        jdbc.update("""
                insert into payments.merchant_accounts (shop_id, country, business_name, status, provider_store_id,
                    api_key_id_enc, api_key_enc, secret_key_version, payout_contact_id, payout_number_enc,
                    payout_number_hash, payout_number_masked)
                values (?, 'CI', 'Chez Awa', 'READY', ?, ?, ?, ?, 'contact-1', ?, 'empreinte', '+225********04')
                """, shopId, "magasin-" + shopId, keyId.data(), key.data(), key.keyVersion(), new byte[] {1});
        var number = cipher.encrypt("+2250700000099", shopId, "payer_number_enc");
        jdbc.update("""
                insert into payments.payments (shop_id, id, order_id, order_number, attempt, method, currency,
                    merchant_amount, fee_amount, gross_amount, collection_rate_bps, payout_rate_bps, shop_host,
                    reference, status, deadline_at, expires_at, payer_number_enc, secret_key_version)
                values (?, ?, ?, 'CA-0001', 1, 'WAVE', 'XOF', 10000, 411, 10411, 250, 150, 'chez-awa.butiki.ci',
                    ?, 'SUCCEEDED', now(), now(), ?, ?)
                """, shopId, paymentId, UUID.randomUUID(), "P" + paymentId, number.data(), number.keyVersion());
        JEKO.stubFor(post("/partner_api/contacts").willReturn(okJson("{\"id\":\"contact-1\"}")));
    }

    // --- CHECK

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aCheckAppliesASuccess(TransferKind kind) throws Exception {
        inReview(kind);
        found("success");

        var response = review(kind, "CHECK");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(body(response).get("observed").asString()).isEqualTo("SUCCESS");
        assertThat(column(kind, "status")).isEqualTo(paid(kind));
        assertThat(column(kind, "blocked_reason")).isNull();
        assertThat(column(kind, "locked_until")).isNull();
        nothingSent();
        Map<String, Object> trace = jdbc.queryForMap("select * from payments.transfer_reviews where target_id = ?", id);
        assertThat(trace)
                .containsEntry("kind", kind.name())
                .containsEntry("shop_id", kind == TransferKind.PLATFORM_PAYOUT ? null : shopId)
                .containsEntry("decision", "CHECK")
                .containsEntry("observed", "SUCCESS")
                .containsEntry("reference", reference)
                .containsEntry("reason", REASON)
                .containsEntry("actor_id", admin);
        assertThat(trace.get("actor_ip_hash")).isNotNull();
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aCheckWithTheTransferIdKeepsItOnceVerified(TransferKind kind) throws Exception {
        inReview(kind);
        nothingFound();
        transferById("wth-9", reference, 1_000_000, "success");

        assertThat(review(kind, "CHECK", "wth-9", REASON).statusCode()).isEqualTo(200);

        assertThat(column(kind, "status")).isEqualTo(paid(kind));
        assertThat(jdbc.queryForObject(
                        "select provider_transfer_id from payments.transfer_reviews where target_id = ?",
                        String.class,
                        id))
                .isEqualTo("wth-9");
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void theTransferOfAnotherOrderIsRefused(TransferKind kind) throws Exception {
        inReview(kind);
        transferById("autre", "R-autre", 1_000_000, "success");
        transferById("montant", reference, 900_000, "success");
        JEKO.stubFor(get(TRANSFERS + "/inconnu").willReturn(aResponse().withStatus(404)));

        for (String transferId : List.of("autre", "montant", "inconnu", "../transactions")) {
            assertRefused(review(kind, "CHECK", transferId, REASON), 409, "payment.transfer-mismatch");
        }
        assertUntouched(kind);
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aConfirmedFailureGoesBackToTheUsualRetry(TransferKind kind) throws Exception {
        inReview(kind);
        found("error");

        assertThat(body(review(kind, "CHECK")).get("observed").asString()).isEqualTo("ERROR");

        assertThat(column(kind, "status")).isEqualTo("PENDING");
        assertThat(column(kind, "next_attempt_at")).isNotNull();
        assertThat(openAttempts(kind)).isZero();
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aPendingTransferIsFollowedAgain(TransferKind kind) throws Exception {
        inReview(kind);
        found("pending");

        assertThat(body(review(kind, "CHECK")).get("observed").asString()).isEqualTo("PENDING");

        assertThat(column(kind, "status")).isEqualTo("SUBMITTED");
        assertThat(column(kind, "next_attempt_at")).isNotNull();
        assertThat(openAttempts(kind)).isEqualTo(1);
        nothingSent();
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aCheckThatFindsNothingChangesNothingButIsRecorded(TransferKind kind) throws Exception {
        inReview(kind);
        nothingFound();

        assertThat(body(review(kind, "CHECK")).get("observed").asString()).isEqualTo("ABSENT");

        assertThat(column(kind, "status")).isEqualTo("BLOCKED");
        assertThat(column(kind, "blocked_reason")).isEqualTo("REVIEW_REQUIRED");
        assertThat(openAttempts(kind)).isEqualTo(1);
        assertThat(reviews()).isEqualTo(1);
    }

    // --- NOT_SENT

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aTransferNeverSentCanBeRestartedWithANewReference(TransferKind kind) throws Exception {
        inReview(kind);
        nothingFound();

        var response = review(kind, "NOT_SENT");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(column(kind, "status")).isEqualTo("BLOCKED");
        assertThat(column(kind, "blocked_reason")).isEqualTo("TRANSFER_REFUSED");
        assertThat(openAttempts(kind)).isZero();
        nothingSent();
        if (kind != TransferKind.PLATFORM_PAYOUT) {
            assertThat(jdbc.queryForObject(
                            "select detail->>'reference' from payments.payment_events where shop_id = ? and type = ?",
                            String.class,
                            shopId,
                            kind + "_REVIEWED"))
                    .isEqualTo(reference);
        }
        if (kind == TransferKind.PAYOUT) {
            assertThat(jdbc.queryForObject(
                            "select payload->>'reason' from payments.outbox_events where shop_id = ?"
                                    + " and type = 'payments.payout.blocked'",
                            String.class,
                            shopId))
                    .isEqualTo("TRANSFER_REFUSED");
        }

        accept("success");
        assertThat(restart(kind).statusCode()).isEqualTo(200);
        awaitStatus(kind, paid(kind));

        var sent = JEKO.findAll(postRequestedFor(urlEqualTo(TRANSFERS)));
        assertThat(sent).hasSize(1);
        assertThat(sent.getFirst().getBodyAsString()).doesNotContain(reference);
        JEKO.verify(postRequestedFor(urlEqualTo(TRANSFERS))
                .withRequestBody(matchingJsonPath("$.contactId", equalTo("contact-1")))
                .withRequestBody(matchingJsonPath("$.amountCents", equalTo("1000000"))));
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aRecentAttemptCannotBeDeclaredNeverSent(TransferKind kind) throws Exception {
        inReview(kind, "23 hours");
        nothingFound();

        assertRefused(review(kind, "NOT_SENT"), 409, "payment.review-too-early");

        assertUntouched(kind);
    }

    /** Chaque renvoi a pu créer le transfert : un vieil essai renvoyé récemment n'est pas encore « jamais parti ». */
    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void anOldAttemptSentAgainRecentlyCannotBeDeclaredNeverSent(TransferKind kind) throws Exception {
        inReview(kind, "72 hours");
        nothingFound();
        String table = switch (kind) {
            case PAYOUT -> "payout_attempts";
            case REFUND -> "refunds";
            case PLATFORM_PAYOUT -> "platform_payout_attempts";
        };
        jdbc.update(
                "update payments." + table + " set last_sent_at = now() - interval '23 hours' where reference = ?",
                reference);

        assertRefused(review(kind, "NOT_SENT"), 409, "payment.review-too-early");

        assertUntouched(kind);
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aTransferKnownToJekoCannotBeDeclaredNeverSent(TransferKind kind) throws Exception {
        inReview(kind);
        for (String status : List.of("success", "pending", "error")) {
            found(status);
            assertRefused(review(kind, "NOT_SENT"), 409, "payment.transfer-found");
        }
        // Même avec un autre montant : quelque chose est parti sous cette référence.
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(transactions(reference, "success", 900_000, 1)));
        assertRefused(review(kind, "NOT_SENT"), 409, "payment.transfer-found");

        assertUntouched(kind);
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void withoutACompleteAnswerNothingIsDecided(TransferKind kind) throws Exception {
        inReview(kind);
        List<ResponseDefinitionBuilder> answers = List.of(
                aResponse().withStatus(500),
                okJson("{\"total\":\"?\""),
                // Une liste plus longue que ce qui est lu : l'absence n'est pas prouvée.
                transactions("autre", "success", 1_000_000, 1_000_000));
        for (var answer : answers) {
            JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(answer));
            for (String decision : List.of("CHECK", "NOT_SENT")) {
                assertRefused(review(kind, decision), 503, "payment.provider-unavailable");
            }
        }
        assertUntouched(kind);
    }

    // --- Refus

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void onlyAnAdminWhoSignedInRecentlyDecides(TransferKind kind) throws Exception {
        inReview(kind);
        found("success");
        String path = path(kind) + "/review";
        String body = "{\"decision\":\"CHECK\",\"reason\":\"" + REASON + "\"}";
        Instant now = Instant.now();

        // Sans jeton, la protection contre les requêtes forgées répond avant l'authentification.
        assertThat(call(path, null, body).statusCode()).isEqualTo(403);
        assertThat(call(path, "jeton-invalide", body).statusCode()).isEqualTo(401);
        for (String token : List.of(
                issuer.platform(admin, "SUPPORT", true, now),
                issuer.platform(admin, "ADMIN", false, now),
                issuer.customer(admin),
                issuer.owner(admin, shopId))) {
            assertRefused(call(path, token, body), 403, "auth.forbidden");
        }
        assertRefused(
                call(path, issuer.platform(admin, "ADMIN", true, now.minusSeconds(700)), body),
                403,
                "auth.reauthentication-required");

        assertUntouched(kind);
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void anInvalidRequestIsRefused(TransferKind kind) throws Exception {
        inReview(kind);
        found("success");

        for (String reason : new String[] {null, "", "  ab  ", "x".repeat(501)}) {
            assertRefused(review(kind, "CHECK", null, reason), 400, "payment.invalid-reason");
        }
        assertRefused(review(kind, "MARK_PAID"), 400, "payment.invalid-decision");
        assertRefused(review(kind, null), 400, "payment.invalid-decision");
        assertRefused(review(kind, "NOT_SENT", "wth-1", REASON), 400, "payment.invalid-decision");
        assertUntouched(kind);

        UUID known = id;
        id = UUID.randomUUID();
        assertRefused(review(kind, "CHECK"), 404, "payment.not-found");
        id = known;
        if (kind != TransferKind.PLATFORM_PAYOUT) {
            // Le transfert d'une autre boutique n'est pas trouvé.
            UUID owner = shopId;
            shopId = UUID.randomUUID();
            assertRefused(review(kind, "CHECK"), 404, "payment.not-found");
            shopId = owner;
        }
        jdbc.update("update payments." + table(kind) + " set blocked_reason = 'TRANSFER_REFUSED' where id = ?", id);
        assertRefused(review(kind, "CHECK"), 409, "payment.not-in-review");
    }

    // --- Concurrence

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void simultaneousDecisionsHaveOneEffect(TransferKind kind) throws Exception {
        inReview(kind);
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(empty().withFixedDelay(300)));
        var start = new CountDownLatch(1);
        var calls = new ArrayList<CompletableFuture<HttpResponse<String>>>();
        for (int i = 0; i < 8; i++) {
            calls.add(CompletableFuture.supplyAsync(() -> {
                try {
                    start.await();
                    return review(kind, "NOT_SENT");
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }));
        }
        start.countDown();

        int accepted = 0;
        for (var call : calls) {
            var response = call.get();
            if (response.statusCode() == 200) {
                accepted++;
            } else {
                assertThat(response.statusCode()).isEqualTo(409);
                assertThat(response.body()).containsAnyOf("payment.busy", "payment.not-in-review");
            }
        }
        assertThat(accepted).isEqualTo(1);
        assertThat(reviews()).isEqualTo(1);
        assertThat(column(kind, "blocked_reason")).isEqualTo("TRANSFER_REFUSED");
    }

    @ParameterizedTest
    @EnumSource(value = TransferKind.class, names = "PLATFORM_PAYOUT", mode = EnumSource.Mode.EXCLUDE)
    void aDecisionDuringAWebhookWaits(TransferKind kind) throws Exception {
        inReview(kind);
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS))
                .willReturn(transactions(reference, "success", 1_000_000, 1).withFixedDelay(2_000)));
        var webhook = CompletableFuture.supplyAsync(() -> webhook(kind));
        await(() -> column(kind, "locked_until") != null);

        assertRefused(review(kind, "CHECK"), 409, "payment.busy");

        assertThat(webhook.get()).isTrue();
        assertThat(column(kind, "status")).isEqualTo(paid(kind));
        assertThat(reviews()).isZero();
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aWebhookDuringADecisionComesBackLater(TransferKind kind) throws Exception {
        inReview(kind);
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(empty().withFixedDelay(2_000)));
        var decision = CompletableFuture.supplyAsync(() -> {
            try {
                return review(kind, "NOT_SENT").statusCode();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        await(() -> column(kind, "locked_until") != null);

        assertThat(webhook(kind)).isFalse();

        assertThat(decision.get()).isEqualTo(200);
        found("success");
        assertThat(webhook(kind)).isTrue();
        assertThat(column(kind, "status")).isEqualTo(paid(kind));
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aDecisionWhoseReservationWasTakenOverSavesNothing(TransferKind kind) throws Exception {
        inReview(kind);
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(empty().withFixedDelay(2_000)));
        var decision = CompletableFuture.supplyAsync(() -> {
            try {
                return review(kind, "NOT_SENT");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        await(() -> column(kind, "locked_until") != null);
        jdbc.update("update payments." + table(kind) + " set version = version + 1 where id = ?", id);

        assertRefused(decision.get(), 409, "payment.busy");

        jdbc.update("update payments." + table(kind) + " set locked_until = null where id = ?", id);
        assertUntouched(kind);
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aRestartDuringALateWebhookIsNeverOverwritten(TransferKind kind) throws Exception {
        declaredNotSent(kind);
        double before = contradicted(kind);
        accept("pending");
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS))
                .willReturn(transactions(reference, "success", 1_000_000, 1).withFixedDelay(2_000)));
        var webhook = CompletableFuture.supplyAsync(() -> webhook(kind));
        await(() -> column(kind, "locked_until") != null);

        assertThat(restart(kind).statusCode()).isEqualTo(200);

        assertThatThrownBy(webhook::get).hasRootCauseInstanceOf(TakenOverException.class);
        // La relance relit d'abord Jèko : le premier transfert est retrouvé, aucun autre ne part.
        awaitStatus(kind, paid(kind));
        assertThat(webhook(kind)).isTrue();
        assertThat(contradicted(kind)).isEqualTo(before);
        nothingSent();
    }

    // --- Relance après « jamais parti »

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aTransferThatAppearedSinceTheDecisionIsNotSentAgain(TransferKind kind) throws Exception {
        declaredNotSent(kind);
        found("success");

        assertThat(restart(kind).statusCode()).isEqualTo(200);

        awaitStatus(kind, paid(kind));
        nothingSent();
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void nothingLeavesWhileTheDeclaredTransferIsUnreadable(TransferKind kind) throws Exception {
        declaredNotSent(kind);
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(aResponse().withStatus(500)));
        accept("success");

        assertThat(restart(kind).statusCode()).isEqualTo(200);

        await(() -> "1".equals(column(kind, "check_count")) && column(kind, "locked_until") == null);
        assertThat(column(kind, "status")).isEqualTo("PENDING");
        nothingSent();

        nothingFound();
        jdbc.update("update payments." + table(kind) + " set next_attempt_at = now() where id = ?", id);
        awaitStatus(kind, paid(kind));
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    /** Le premier transfert a réussi et le second échoue : la reprise automatique ne doit pas en envoyer un troisième. */
    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aFailedSecondTransferFallsBackOnTheFirst(TransferKind kind) throws Exception {
        declaredNotSent(kind);
        accept("error");

        assertThat(restart(kind).statusCode()).isEqualTo(200);
        await(() -> "1".equals(column(kind, "failure_count")) && column(kind, "locked_until") == null);
        assertThat(column(kind, "status")).isEqualTo("PENDING");

        found("success");
        jdbc.update("update payments." + table(kind) + " set next_attempt_at = now() where id = ?", id);

        awaitStatus(kind, paid(kind));
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    // --- Webhook tardif

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aLateSuccessIsAttachedWhenNothingElseLeft(TransferKind kind) throws Exception {
        declaredNotSent(kind);
        double before = contradicted(kind);
        found("success");

        assertThat(webhook(kind)).isTrue();

        assertThat(column(kind, "status")).isEqualTo(paid(kind));
        assertThat(contradicted(kind)).isEqualTo(before);
        // Reçu une seconde fois : rien de plus.
        assertThat(webhook(kind)).isTrue();
        assertThat(contradicted(kind)).isEqualTo(before);
        assertThat(restart(kind).statusCode()).isEqualTo(409);
        nothingSent();
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aLateSuccessReplacesAnAttemptThatSurelyDidNotLeave(TransferKind kind) throws Exception {
        declaredNotSent(kind);
        double before = contradicted(kind);
        openAttempt(kind, 2, "nouvel-essai-" + id, false);
        found("success");

        assertThat(webhook(kind)).isTrue();

        assertThat(column(kind, "status")).isEqualTo(paid(kind));
        assertThat(contradicted(kind)).isEqualTo(before);
        assertThat(kind == TransferKind.REFUND ? column(kind, "reference") : succeededReference(kind))
                .isEqualTo(reference);
        nothingSent();
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aLatePendingTransferIsFollowedAgain(TransferKind kind) throws Exception {
        declaredNotSent(kind);
        found("pending");

        assertThat(webhook(kind)).isTrue();

        assertThat(column(kind, "status")).isEqualTo("SUBMITTED");
        assertThat(openAttempts(kind)).isEqualTo(1);
        assertThat(restart(kind).statusCode()).isEqualTo(409);
        nothingSent();
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aLateSuccessAfterANewTransferRaisesTheAlert(TransferKind kind) throws Exception {
        declaredNotSent(kind);
        double before = contradicted(kind);
        accept("success");
        assertThat(restart(kind).statusCode()).isEqualTo(200);
        awaitStatus(kind, paid(kind));

        // Illisible : à reprendre, jamais classé sans bruit.
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(aResponse().withStatus(500)));
        assertThat(webhook(kind)).isFalse();
        assertThat(contradicted(kind)).isEqualTo(before);

        // Échoué : la décision était juste.
        found("error");
        assertThat(webhook(kind)).isTrue();
        assertThat(contradicted(kind)).isEqualTo(before);

        found("success");
        assertThat(webhook(kind)).isTrue();
        assertThat(contradicted(kind)).isEqualTo(before + 1);
        assertThat(column(kind, "status")).isEqualTo(paid(kind));
        assertThat(column(kind, "locked_until")).isNull();
        JEKO.verify(1, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    /** Aucune lecture planifiée ne suit un transfert déclaré jamais parti : son webhook ne s'abandonne pas sans bruit. */
    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void aLateWebhookGivenUpRaisesTheAlert(TransferKind kind) throws Exception {
        declaredNotSent(kind);
        double before = contradicted(kind);
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(aResponse().withStatus(500)));
        UUID entry = UUID.randomUUID();
        jdbc.update(
                """
                insert into payments.webhook_inbox (shop_id, id, event, dedup_key, body, attempts, next_attempt_at)
                values (?, ?, 'TRANSACTION_COMPLETED', ?, ?::jsonb, 4, now())
                """,
                kind == TransferKind.PLATFORM_PAYOUT ? PlatformAccounts.INBOX_SHOP : shopId,
                entry,
                entry.toString(),
                "{\"transactionDetails\":{\"id\":\"txn-1\",\"reference\":\"" + reference + "\"}}");

        await(() -> jdbc.queryForObject(
                "select processed_at is not null from payments.webhook_inbox where id = ?", Boolean.class, entry));

        assertThat(contradicted(kind)).isEqualTo(before + 1);
        assertThat(column(kind, "blocked_reason")).isEqualTo("TRANSFER_REFUSED");
    }

    @Test
    void aLateSuccessAfterTheBuyerWasRefundedRaisesTheAlert() throws Exception {
        declaredNotSent(TransferKind.PAYOUT);
        double before = contradicted(TransferKind.PAYOUT);
        jdbc.update("update payments.payouts set status = 'CANCELLED', blocked_reason = null where id = ?", id);
        found("success");

        assertThat(webhook(TransferKind.PAYOUT)).isTrue();

        assertThat(contradicted(TransferKind.PAYOUT)).isEqualTo(before + 1);
        assertThat(column(TransferKind.PAYOUT, "status")).isEqualTo("CANCELLED");
    }

    @Test
    void theWebhookOfAnotherShopFindsNothing() throws Exception {
        declaredNotSent(TransferKind.PAYOUT);
        found("success");
        shopId = UUID.randomUUID();

        assertThat(webhook(TransferKind.PAYOUT)).isTrue();

        assertThat(column(TransferKind.PAYOUT, "status")).isEqualTo("BLOCKED");
    }

    // --- Relance d'un virement vers Butiki

    @Test
    void anUncertainTransferToButikiIsNotRestarted() throws Exception {
        inReview(TransferKind.PLATFORM_PAYOUT);

        assertRefused(restart(TransferKind.PLATFORM_PAYOUT), 409, "payment.not-retryable");
        assertUntouched(TransferKind.PLATFORM_PAYOUT);

        id = UUID.randomUUID();
        assertRefused(restart(TransferKind.PLATFORM_PAYOUT), 404, "payment.not-found");
    }

    @Test
    void aRestartedTransferToButikiIsRecordedOnceAndKeepsTheNumberHold() throws Exception {
        inReview(TransferKind.PLATFORM_PAYOUT);
        jdbc.update("update payments.platform_payout_attempts set status = 'FAILED' where payout_id = ?", id);
        jdbc.update("update payments.platform_payouts set blocked_reason = 'INSUFFICIENT_BALANCE' where id = ?", id);
        // Le numéro configuré n'est plus celui du contact enregistré.
        jdbc.update("""
                insert into payments.platform_accounts (country, payout_contact_id, payout_number_hash)
                values ('SN', 'ancien-contact', 'ancien')
                """);
        accept("success");
        String path = path(TransferKind.PLATFORM_PAYOUT) + "/retry";
        assertRefused(
                call(path, issuer.platform(admin, "SUPPORT", true, Instant.now()), "{\"reason\":\"Solde remis\"}"),
                403,
                "auth.forbidden");
        assertRefused(call(path, adminToken(), "{\"reason\":\"\"}"), 400, "payment.invalid-reason");

        var first = CompletableFuture.supplyAsync(() -> restartQuietly());
        var second = CompletableFuture.supplyAsync(() -> restartQuietly());

        assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(200, 409);
        assertThat(jdbc.queryForObject(
                        "select count(*) from payments.transfer_reviews where target_id = ? and decision = 'RETRY'"
                                + " and observed is null and reference is null",
                        Integer.class,
                        id))
                .isEqualTo(1);
        await(() -> jdbc.queryForObject(
                "select status = 'PENDING' and next_attempt_at > now() + interval '23 hours'"
                        + " from payments.platform_payouts where id = ?",
                Boolean.class,
                id));
        nothingSent();
    }

    // --- Journal

    @Test
    void theJournalIsAppendOnly() throws Exception {
        inReview(TransferKind.PAYOUT);
        nothingFound();
        review(TransferKind.PAYOUT, "CHECK");

        assertThatThrownBy(() ->
                        jdbc.update("update payments.transfer_reviews set reason = 'autre' where target_id = ?", id))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("delete from payments.transfer_reviews where target_id = ?", id))
                .isInstanceOf(DataAccessException.class);
        assertThat(reviews()).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(TransferKind.class)
    void withoutItsTraceADecisionHasNoEffect(TransferKind kind) throws Exception {
        inReview(kind);
        nothingFound();
        jdbc.execute(
                "alter table payments.transfer_reviews add constraint ck_test check (reason <> 'panne') not valid");
        try {
            assertThat(review(kind, "NOT_SENT", null, "panne").statusCode()).isEqualTo(500);
        } finally {
            jdbc.execute("alter table payments.transfer_reviews drop constraint ck_test");
        }
        assertUntouched(kind);
    }

    // --- Données

    private static String table(TransferKind kind) {
        return switch (kind) {
            case PAYOUT -> "payouts";
            case REFUND -> "refunds";
            case PLATFORM_PAYOUT -> "platform_payouts";
        };
    }

    private static String paid(TransferKind kind) {
        return kind == TransferKind.REFUND ? "COMPLETED" : "PAID_OUT";
    }

    private void inReview(TransferKind kind) {
        inReview(kind, "25 hours");
    }

    /** Un transfert introuvable et refusé au renvoi, tel que le traitement automatique le laisse. */
    private void inReview(TransferKind kind, String age) {
        switch (kind) {
            case PAYOUT -> jdbc.update("""
                    insert into payments.payouts (shop_id, id, payment_id, order_id, order_number, amount, currency,
                        status, blocked_reason, attempt_count)
                    select shop_id, ?, id, order_id, order_number, 10000, 'XOF', 'BLOCKED', 'REVIEW_REQUIRED', 1
                    from payments.payments where shop_id = ?
                    """, id, shopId);
            case REFUND -> jdbc.update("""
                    insert into payments.refunds (shop_id, id, payment_id, order_id, order_number, amount, currency,
                        mode, cause, status, blocked_reason, attempt_count, contact_id, created_at)
                    select shop_id, ?, id, order_id, order_number, 10000, 'XOF', 'TRANSFER_FROM_STORE',
                        'ORDER_REFUNDED', 'BLOCKED', 'REVIEW_REQUIRED', 1, 'contact-1', now() - ?::interval
                    from payments.payments where shop_id = ?
                    """, id, age, shopId);
            case PLATFORM_PAYOUT -> jdbc.update("""
                    insert into payments.platform_payouts (id, country, business_day, chunk, amount, currency, status,
                        blocked_reason, attempt_count)
                    values (?, 'SN', date '2020-01-01', ?, 10000, 'XOF', 'BLOCKED', 'REVIEW_REQUIRED', 1)
                    """, id, id.hashCode());
        }
        attempt(kind, 1, reference, true, age);
    }

    private void attempt(TransferKind kind, int number, String attemptReference, boolean maybeSent, String age) {
        switch (kind) {
            case PAYOUT -> jdbc.update("""
                    insert into payments.payout_attempts (shop_id, payout_id, number, reference, contact_id, amount,
                        status, maybe_sent, created_at)
                    values (?, ?, ?, ?, 'contact-1', 10000, 'OPEN', ?, now() - ?::interval)
                    """, shopId, id, number, attemptReference, maybeSent, age);
            case REFUND -> jdbc.update("""
                    update payments.refunds set reference = ?, maybe_sent = ?, attempt_count = ?,
                        attempt_started_at = now() - ?::interval
                    where id = ?
                    """, attemptReference, maybeSent, number, age, id);
            case PLATFORM_PAYOUT -> jdbc.update("""
                    insert into payments.platform_payout_attempts (payout_id, number, reference, contact_id, amount,
                        status, maybe_sent, created_at)
                    values (?, ?, ?, 'contact-1', 10000, 'OPEN', ?, now() - ?::interval)
                    """, id, number, attemptReference, maybeSent, age);
        }
    }

    /** Relancé, mais Jèko n'a encore rien reçu ; la tâche planifiée ne le prend pas. */
    private void openAttempt(TransferKind kind, int number, String attemptReference, boolean maybeSent) {
        attempt(kind, number, attemptReference, maybeSent, "1 minute");
        jdbc.update(
                "update payments." + table(kind)
                        + " set status = 'PENDING', blocked_reason = null, attempt_count = ? where id = ?",
                number,
                id);
    }

    private void declaredNotSent(TransferKind kind) throws Exception {
        inReview(kind);
        nothingFound();
        assertThat(review(kind, "NOT_SENT").statusCode()).isEqualTo(200);
    }

    private int openAttempts(TransferKind kind) {
        return switch (kind) {
            case PAYOUT ->
                jdbc.queryForObject(
                        "select count(*) from payments.payout_attempts where payout_id = ? and status = 'OPEN'",
                        Integer.class,
                        id);
            case REFUND ->
                jdbc.queryForObject(
                        "select count(reference) from payments.refunds where id = ? and maybe_sent", Integer.class, id);
            case PLATFORM_PAYOUT ->
                jdbc.queryForObject(
                        "select count(*) from payments.platform_payout_attempts where payout_id = ? and status = 'OPEN'",
                        Integer.class,
                        id);
        };
    }

    private String succeededReference(TransferKind kind) {
        return jdbc.queryForObject(
                "select reference from payments." + (kind == TransferKind.PAYOUT ? "" : "platform_")
                        + "payout_attempts where payout_id = ? and status = 'SUCCEEDED'",
                String.class,
                id);
    }

    private String column(TransferKind kind, String name) {
        return jdbc.queryForObject(
                "select " + name + "::text from payments." + table(kind) + " where id = ?", String.class, id);
    }

    private int reviews() {
        return jdbc.queryForObject(
                "select count(*) from payments.transfer_reviews where target_id = ?", Integer.class, id);
    }

    private void assertUntouched(TransferKind kind) {
        assertThat(column(kind, "status")).isEqualTo("BLOCKED");
        assertThat(column(kind, "blocked_reason")).isEqualTo("REVIEW_REQUIRED");
        assertThat(column(kind, "locked_until")).isNull();
        assertThat(openAttempts(kind)).isEqualTo(1);
        assertThat(reviews()).isZero();
        nothingSent();
    }

    private double contradicted(TransferKind kind) {
        return metrics.get("butiki.payments.reviews.contradicted")
                .tag("kind", kind.name())
                .counter()
                .count();
    }

    private void awaitStatus(TransferKind kind, String status) {
        await(() -> status.equals(column(kind, "status")) && column(kind, "locked_until") == null);
    }

    private static void await(BooleanSupplier condition) {
        long end = System.nanoTime() + 30_000_000_000L;
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("délai dépassé").isLessThan(end);
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // --- Faux Jèko

    /** Les pannes simulées par un test ouvriraient le disjoncteur pour les suivants. */
    private void closeCircuits() {
        Object calls = ReflectionTestUtils.getField(jeko, "calls");
        var breakers = (CircuitBreakerRegistry) ReflectionTestUtils.getField(calls, "breakers");
        breakers.getAllCircuitBreakers().forEach(CircuitBreaker::reset);
    }

    private static void nothingSent() {
        JEKO.verify(0, postRequestedFor(urlEqualTo(TRANSFERS)));
    }

    private static ResponseDefinitionBuilder empty() {
        return okJson("{\"total\":0,\"perPage\":100,\"data\":[]}");
    }

    private static void nothingFound() {
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(empty()));
    }

    private void found(String status) {
        JEKO.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(transactions(reference, status, 1_000_000, 1)));
    }

    private static ResponseDefinitionBuilder transactions(String reference, String status, long cents, long total) {
        return okJson("""
                {"total":%d,"perPage":100,"data":[{"id":"txn-1","type":"transfer","status":"%s","reference":"%s",
                 "amount":{"amount":%d,"currency":"XOF"},"fees":{"amount":15000,"currency":"XOF"}}]}""".formatted(total, status, reference, cents));
    }

    private static void transferById(String transferId, String reference, long cents, String status) {
        JEKO.stubFor(get(TRANSFERS + "/" + transferId)
                .willReturn(okJson("""
                {"id":"%s","reference":"%s","status":"%s","amount":{"amount":%d,"currency":"XOF"},
                 "fees":{"amount":15000,"currency":"XOF"}}""".formatted(transferId, reference, status, cents))));
    }

    private static void accept(String status) {
        JEKO.stubFor(post(TRANSFERS).willReturn(okJson("""
                {"id":"wth-2","status":"%s","amount":{"amount":1000000,"currency":"XOF"},
                 "fees":{"amount":15000,"currency":"XOF"}}""".formatted(status))));
    }

    /** Vrai si tous les traitements considèrent le webhook comme réglé. */
    private boolean webhook(TransferKind kind) {
        UUID inbox = kind == TransferKind.PLATFORM_PAYOUT ? PlatformAccounts.INBOX_SHOP : shopId;
        JsonNode body =
                json.readTree("{\"transactionDetails\":{\"id\":\"txn-1\",\"reference\":\"" + reference + "\"}}");
        boolean settled = true;
        for (JekoEventHandler handler : handlers) {
            if (handler.event().equals("TRANSACTION_COMPLETED")) {
                settled &= handler.handle(inbox, body);
            }
        }
        return settled;
    }

    // --- Appels

    private String path(TransferKind kind) {
        return switch (kind) {
            case PAYOUT -> "/admin/payments/shops/" + shopId + "/payouts/" + id;
            case REFUND -> "/admin/payments/shops/" + shopId + "/refunds/" + id;
            case PLATFORM_PAYOUT -> "/admin/payments/platform-payouts/" + id;
        };
    }

    private String adminToken() {
        return issuer.platform(admin, "ADMIN", true, Instant.now());
    }

    private HttpResponse<String> review(TransferKind kind, String decision) throws Exception {
        return review(kind, decision, null, REASON);
    }

    private HttpResponse<String> review(TransferKind kind, String decision, String transferId, String reason)
            throws Exception {
        var body = new java.util.HashMap<String, Object>();
        body.put("decision", decision);
        body.put("providerTransferId", transferId);
        body.put("reason", reason);
        return call(path(kind) + "/review", adminToken(), json.writeValueAsString(body));
    }

    /** Le propriétaire relance son transfert ; un virement vers Butiki est relancé par l'équipe. */
    private HttpResponse<String> restart(TransferKind kind) throws Exception {
        return switch (kind) {
            case PAYOUT -> call("/shops/" + shopId + "/payouts/" + id + "/retry", owner(), "");
            case REFUND -> call("/shops/" + shopId + "/refunds/" + id + "/retry", owner(), "");
            case PLATFORM_PAYOUT -> call(path(kind) + "/retry", adminToken(), "{\"reason\":\"" + REASON + "\"}");
        };
    }

    private int restartQuietly() {
        try {
            return restart(TransferKind.PLATFORM_PAYOUT).statusCode();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String owner() {
        return issuer.owner(UUID.randomUUID(), shopId);
    }

    private JsonNode body(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json.readTree(response.body());
    }

    private static void assertRefused(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.body()).contains("\"" + code + "\"");
    }

    private HttpResponse<String> call(String path, String token, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
