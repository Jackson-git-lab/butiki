package ci.butiki.payments.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class ReconciliationReportTest {

    private static final Instant NOW = Instant.parse("2026-12-15T03:30:00Z");

    @Test
    void nothingToReportWhenEverythingMatches() {
        // Des frais inconnus ou un écart négatif (moins prélevé que prévu) n'alertent pas.
        assertThat(new ReconciliationReport(NOW, 0, -25, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0).anomalies())
                .isFalse();
    }

    @Test
    void eachMoneyProblemRaisesTheAlert() {
        assertThat(new ReconciliationReport(NOW, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0).anomalies())
                .isTrue();
        assertThat(new ReconciliationReport(NOW, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0).anomalies())
                .isTrue();
        assertThat(new ReconciliationReport(NOW, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0).anomalies())
                .isTrue();
        assertThat(new ReconciliationReport(NOW, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0).anomalies())
                .isTrue();
        assertThat(new ReconciliationReport(NOW, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0).anomalies())
                .isTrue();
        assertThat(new ReconciliationReport(NOW, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0).anomalies())
                .isTrue();
        assertThat(new ReconciliationReport(NOW, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0).anomalies())
                .isTrue();
    }

    @Test
    void platformPayoutProblemsRaiseTheAlert() {
        assertThat(new ReconciliationReport(NOW, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0).anomalies())
                .isTrue();
        assertThat(new ReconciliationReport(NOW, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0).anomalies())
                .isTrue();
        assertThat(new ReconciliationReport(NOW, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0).anomalies())
                .isTrue();
    }

    @Test
    void aLatePlatformPayoutRaisesTheAlert() {
        assertThat(new ReconciliationReport(NOW, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1).anomalies())
                .isTrue();
    }
}
