package ci.butiki.commerce.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.tenancy.PlanLimits.Limits;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlanLimitsTest {

    private final UUID shop = UUID.randomUUID();

    private PlanLimits returning(Optional<Limits> limits) {
        return id -> limits;
    }

    @Test
    void aFeatureOfThePlanIsIncluded() {
        var limits = new Limits("PRO", 100, 3, false, Set.of(PlanLimits.ADVANCED_SEARCH));

        assertThat(returning(Optional.of(limits)).includes(shop, PlanLimits.ADVANCED_SEARCH))
                .isTrue();
        assertThat(returning(Optional.of(limits)).includes(shop, PlanLimits.CSV_IMPORT))
                .isFalse();
    }

    @Test
    void theHistoricalCsvFlagStillCounts() {
        var limits = new Limits("PRO", 100, 3, true);

        assertThat(limits.has(PlanLimits.CSV_IMPORT)).isTrue();
        assertThat(limits.csvImport()).isTrue();
    }

    @Test
    void aFeatureInTheCatalogueSetsTheCsvFlag() {
        assertThat(new Limits("PRO", 100, null, false, Set.of(PlanLimits.CSV_IMPORT)).csvImport())
                .isTrue();
    }

    @Test
    void nothingIsIncludedDuringTheTrial() {
        assertThat(returning(Optional.empty()).includes(shop, PlanLimits.CSV_IMPORT))
                .isFalse();
    }
}
