package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.subscriptions.Plans.Plan;
import ci.butiki.commerce.tenancy.PlanLimits;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PlansTest {

    private final FakeJdbc jdbc = new FakeJdbc();
    private final Plans plans = new Plans(jdbc);

    @Test
    void aPlanCarriesTheFeaturesOfTheCatalogue() {
        jdbc.rows = List.of(Map.of(
                "code",
                "PRO",
                "name",
                "Pro",
                "max_products",
                1000,
                "period_months",
                1,
                "csv_import",
                false,
                "feature",
                "ADVANCED_SEARCH"));

        Plan plan = plans.find("PRO").orElseThrow();

        assertThat(plan.features()).containsExactly("ADVANCED_SEARCH");
        assertThat(plan.includes(PlanLimits.ADVANCED_SEARCH)).isTrue();
        assertThat(plan.includes(PlanLimits.CSV_IMPORT)).isFalse();
        assertThat(jdbc.sql).anyMatch(q -> q.contains("subscriptions.plan_features"));
    }

    @Test
    void theCsvColumnStillGivesTheImport() {
        Plan plan = new Plan("X", "X", 10, null, 1, true, Set.of());

        assertThat(plan.includes(PlanLimits.CSV_IMPORT)).isTrue();
    }
}
