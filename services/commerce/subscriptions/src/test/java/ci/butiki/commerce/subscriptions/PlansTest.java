package ci.butiki.commerce.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;

import ci.butiki.commerce.subscriptions.Plans.Plan;
import ci.butiki.commerce.tenancy.PlanLimits;
import java.sql.Timestamp;
import java.time.Instant;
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
    void allPlansAndActiveCodesAreListed() {
        jdbc.rows = List.of(
                Map.of("code", "PRO", "name", "Pro", "max_products", 10, "period_months", 1, "feature", "TEAM"));
        jdbc.list = List.of("PRO");

        assertThat(plans.all()).extracting(Plan::code).containsExactly("PRO");
        assertThat(plans.activeCodes()).containsExactly("PRO");
    }

    @Test
    void pricesInForceAndUpcomingCarryTheirDate() {
        Instant from = Instant.parse("2027-03-01T00:00:00Z");
        jdbc.rows = List.of(Map.of("currency", "XOF", "amount", 5000L, "valid_from", Timestamp.from(from)));
        Plans.Price expected = new Plans.Price("XOF", 5000, from);

        assertThat(plans.currentAndUpcomingPrices("PRO", from)).containsExactly(expected);
        assertThat(plans.nextPrice("PRO", "XOF", from)).contains(expected);
        assertThat(jdbc.sql).allMatch(q -> q.contains("subscriptions.plan_prices"));
    }

    @Test
    void theCsvColumnStillGivesTheImport() {
        Plan plan = new Plan("X", "X", 10, null, 1, true, Set.of());

        assertThat(plan.includes(PlanLimits.CSV_IMPORT)).isTrue();
    }
}
