package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.PlanLimits;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AdvancedSearchAccessTest {

    private final UUID shop = UUID.randomUUID();
    private final PlanLimits limits = mock(PlanLimits.class);
    private final AdvancedSearchAccess access = new AdvancedSearchAccess(
            limits, new SearchProperties(List.of("PRO", "BUSINESS"), 60, 120, Duration.ofSeconds(60)));

    @Test
    void plansListedIncludeIt() {
        when(limits.forShop(shop)).thenReturn(Optional.of(new PlanLimits.Limits("pro", 5000, 3)));

        assertThat(access.includedFor(shop)).isTrue();
    }

    @Test
    void theCatalogueFeatureIncludesItWhateverTheConfiguration() {
        when(limits.forShop(shop))
                .thenReturn(Optional.of(new PlanLimits.Limits(
                        "NOUVELLE", 5000, 3, false, java.util.Set.of(PlanLimits.ADVANCED_SEARCH))));

        assertThat(access.includedFor(shop)).isTrue();
    }

    @Test
    void otherPlansDoNot() {
        when(limits.forShop(shop)).thenReturn(Optional.of(new PlanLimits.Limits("ESSENTIEL", 200, null)));

        assertThat(access.includedFor(shop)).isFalse();
    }

    @Test
    void aTrialDoesNot() {
        when(limits.forShop(shop)).thenReturn(Optional.empty());

        assertThat(access.includedFor(shop)).isFalse();
    }
}
