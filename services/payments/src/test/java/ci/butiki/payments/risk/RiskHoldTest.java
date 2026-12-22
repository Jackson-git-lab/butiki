package ci.butiki.payments.risk;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.payments.TestTokens;
import ci.butiki.payments.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;

/** Hors mode observation, retenue automatique allumée : retenue posée une fois, alerte une fois, décisions de l'équipe. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"butiki.risk.shadow=false", "butiki.risk.auto-hold.enabled=true"})
@Import({TestcontainersConfiguration.class, TestTokens.class})
class RiskHoldTest extends RiskHoldSupport {

    @Test
    void aReviewCaseHoldsPayoutsFor48HoursAndAlertsTheMerchantOnce() {
        UUID shop = UUID.randomUUID();
        account(shop);

        UUID order = mismatch(shop);

        Instant until = holdUntil(shop);
        assertThat(until)
                .isBetween(
                        Instant.now().plus(Duration.ofHours(47)), Instant.now().plus(Duration.ofHours(49)));
        UUID caseId = caseOf(order);
        var kase = jdbc.queryForMap(
                "select shadow, would_hold, hold_until, flagged_level from payments.risk_cases where id = ?", caseId);
        assertThat(kase)
                .containsEntry("shadow", false)
                .containsEntry("would_hold", false)
                .containsEntry("flagged_level", "REVIEW");
        assertThat(kase.get("hold_until")).isNotNull();
        var placed = jdbc.queryForMap(
                "select actor_id, reason from payments.risk_decisions where case_id = ? and action = 'HOLD_PLACED'",
                caseId);
        assertThat(placed).containsEntry("actor_id", new UUID(0, 0));
        assertThat(flagged(shop)).hasSize(1);
        JsonNode event = json.readTree(flagged(shop).get(0));
        assertThat(event.get("level").asString()).isEqualTo("REVIEW");
        assertThat(event.get("held").asBoolean()).isTrue();
        assertThat(event.get("holdUntil").asString()).isNotBlank();
        assertThat(event.get("orderId").asString()).isEqualTo(order.toString());
        assertThat(event.get("rules").get(0).asString()).isEqualTo("AMOUNT_MISMATCH");
        assertListedInContract(event);

        // Même écart relu : ni deuxième retenue, ni deuxième alerte, ni deuxième ligne au journal.
        job.mismatches();
        assertThat(holdUntil(shop)).isEqualTo(until);
        assertThat(flagged(shop)).hasSize(1);
        assertThat(count("select count(*) from payments.risk_decisions where case_id = ?", caseId))
                .isEqualTo(1);
    }

    @Test
    void aShopWithoutPaymentAccountHasNothingToHoldButIsStillAlerted() {
        UUID shop = UUID.randomUUID();

        mismatch(shop);

        assertThat(holdUntil(shop)).isNull();
        assertThat(flagged(shop))
                .singleElement()
                .satisfies(e ->
                        assertThat(json.readTree(e).get("held").asBoolean()).isFalse());
    }

    @Test
    void anAdminReleasesOnceAndTheHoldIsNotPlacedAgain() throws Exception {
        UUID shop = UUID.randomUUID();
        account(shop);
        UUID order = mismatch(shop);
        UUID caseId = caseOf(order);
        String admin = tokens.platform(UUID.randomUUID(), "ADMIN", true, Instant.now());
        String path = "/admin/risk/cases/" + caseId + "/decision";
        String release = "{\"decision\":\"RELEASE_HOLD\",\"reason\":\"Commerçant joint par téléphone\"}";

        var done = call("POST", path, release, admin);

        assertThat(done.statusCode()).isEqualTo(200);
        assertThat(body(done).get("shopHoldUntil").isNull()).isTrue();
        assertThat(holdUntil(shop)).isNull();
        var row = jdbc.queryForMap(
                "select reason, actor_ip_hash from payments.risk_decisions where case_id = ? and action = 'HOLD_RELEASED'",
                caseId);
        assertThat(row).containsEntry("reason", "Commerçant joint par téléphone");
        // Rejoué : plus rien à lever, aucune ligne de plus.
        var again = call("POST", path, release, admin);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(body(again).get("code").asString()).isEqualTo("risk.no-hold");
        assertThat(count(
                        "select count(*) from payments.risk_decisions where case_id = ? and action = 'HOLD_RELEASED'",
                        caseId))
                .isEqualTo(1);
        // Le dossier reste ouvert, et un nouvel écart sur le même dossier ne rétablit pas la retenue.
        job.mismatches();
        assertThat(holdUntil(shop)).isNull();
    }

    @Test
    void anAdminExtendsTheHoldWithinTheConfiguredLimit() throws Exception {
        UUID shop = UUID.randomUUID();
        account(shop);
        UUID caseId = caseOf(mismatch(shop));
        Instant before = holdUntil(shop);
        String admin = tokens.platform(UUID.randomUUID(), "ADMIN", true, Instant.now());
        String path = "/admin/risk/cases/" + caseId + "/decision";

        var done = call(
                "POST",
                path,
                "{\"decision\":\"EXTEND_HOLD\",\"reason\":\"Pièces demandées\",\"extendHours\":24}",
                admin);

        assertThat(done.statusCode()).isEqualTo(200);
        assertThat(holdUntil(shop)).isEqualTo(before.plus(Duration.ofHours(24)));
        assertThat(count(
                        "select count(*) from payments.risk_decisions where case_id = ? and action = 'HOLD_EXTENDED'",
                        caseId))
                .isEqualTo(1);
        for (String hours : new String[] {"0", "-5", "169"}) {
            var refused = call(
                    "POST",
                    path,
                    "{\"decision\":\"EXTEND_HOLD\",\"reason\":\"Pièces demandées\",\"extendHours\":" + hours + "}",
                    admin);
            assertThat(refused.statusCode()).isEqualTo(400);
            assertThat(body(refused).get("code").asString()).isEqualTo("risk.invalid-extension");
        }
        assertThat(holdUntil(shop)).isEqualTo(before.plus(Duration.ofHours(24)));
    }

    @Test
    void extendingWithoutAHoldIsRefused() throws Exception {
        UUID shop = UUID.randomUUID();
        UUID order = mismatch(shop);
        String admin = tokens.platform(UUID.randomUUID(), "ADMIN", true, Instant.now());

        var refused = call(
                "POST",
                "/admin/risk/cases/" + caseOf(order) + "/decision",
                "{\"decision\":\"EXTEND_HOLD\",\"reason\":\"Pièces demandées\"}",
                admin);

        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(body(refused).get("code").asString()).isEqualTo("risk.no-hold");
    }

    @Test
    void onlyARecentlyAuthenticatedAdminCanChangeTheHold() throws Exception {
        UUID shop = UUID.randomUUID();
        account(shop);
        UUID caseId = caseOf(mismatch(shop));
        UUID account = UUID.randomUUID();
        String path = "/admin/risk/cases/" + caseId + "/decision";
        String release = "{\"decision\":\"RELEASE_HOLD\",\"reason\":\"Commerçant joint\"}";

        for (String token : new String[] {
            tokens.platform(account, "SUPPORT", true, Instant.now()),
            tokens.platform(account, "ADMIN", false, Instant.now()),
            tokens.platform(account, "ADMIN", true, Instant.now().minusSeconds(700)),
            tokens.customer(account)
        }) {
            assertThat(call("POST", path, release, token).statusCode()).isEqualTo(403);
        }
        assertThat(holdUntil(shop)).isNotNull();
        // Le support voit la retenue sur le dossier.
        var detail = body(call(
                "GET", "/admin/risk/cases/" + caseId, null, tokens.platform(account, "SUPPORT", true, Instant.now())));
        assertThat(detail.get("shopHoldUntil").isNull()).isFalse();
        assertThat(detail.at("/summary/holdUntil").isNull()).isFalse();
    }
}
