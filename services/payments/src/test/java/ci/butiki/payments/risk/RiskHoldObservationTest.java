package ci.butiki.payments.risk;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.payments.TestTokens;
import ci.butiki.payments.TestcontainersConfiguration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Mode observation (réglage par défaut), même avec la retenue automatique allumée : rien n'est retenu ni envoyé. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "butiki.risk.auto-hold.enabled=true")
@Import({TestcontainersConfiguration.class, TestTokens.class})
class RiskHoldObservationTest extends RiskHoldSupport {

    @Test
    void theCaseSaysItWouldHaveHeldButNothingIsHeldOrSent() throws Exception {
        UUID shop = UUID.randomUUID();
        account(shop);

        UUID order = mismatch(shop);

        UUID caseId = caseOf(order);
        var kase = jdbc.queryForMap(
                "select shadow, would_hold, hold_until, flagged_level from payments.risk_cases where id = ?", caseId);
        assertThat(kase).containsEntry("shadow", true).containsEntry("would_hold", true);
        assertThat(kase.get("hold_until")).isNull();
        assertThat(kase.get("flagged_level")).isNull();
        assertThat(holdUntil(shop)).isNull();
        assertThat(flagged(shop)).isEmpty();
        assertThat(count("select count(*) from payments.risk_decisions where case_id = ?", caseId))
                .isZero();
        var detail = body(call(
                "GET",
                "/admin/risk/cases/" + caseId,
                null,
                tokens.platform(UUID.randomUUID(), "SUPPORT", true, Instant.now())));
        assertThat(detail.at("/summary/wouldHold").asBoolean()).isTrue();
    }
}
