package ci.butiki.payments.risk;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.payments.TestTokens;
import ci.butiki.payments.TestcontainersConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Hors observation mais retenue automatique éteinte (réglage par défaut) : le commerçant est prévenu, rien n'est retenu. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "butiki.risk.shadow=false")
@Import({TestcontainersConfiguration.class, TestTokens.class})
class RiskAlertOnlyTest extends RiskHoldSupport {

    @Test
    void theMerchantIsAlertedWithoutAnyHold() {
        UUID shop = UUID.randomUUID();
        account(shop);

        UUID order = mismatch(shop);

        assertThat(holdUntil(shop)).isNull();
        assertThat(flagged(shop)).hasSize(1);
        var event = json.readTree(flagged(shop).get(0));
        assertThat(event.get("held").asBoolean()).isFalse();
        assertThat(event.has("holdUntil")).isFalse();
        assertListedInContract(event);
        assertThat(jdbc.queryForObject(
                        "select would_hold from payments.risk_cases where subject_id = ?", Boolean.class, order))
                .isFalse();
        // Rejoué : toujours une seule alerte.
        job.mismatches();
        assertThat(flagged(shop)).hasSize(1);
    }

    @Test
    void theAlertCarriesNoPersonalData() {
        UUID shop = UUID.randomUUID();

        mismatch(shop);

        assertThat(String.join("", flagged(shop)))
                .doesNotContain("phone")
                .doesNotContain("name")
                .doesNotContain("+225");
    }
}
