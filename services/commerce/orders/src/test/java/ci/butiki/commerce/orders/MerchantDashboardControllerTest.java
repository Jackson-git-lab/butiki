package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MerchantDashboardControllerTest {

    @Test
    void returnsTheDashboardOfTheCurrentShop() {
        var dashboard = mock(MerchantDashboard.class);
        var expected = new DashboardResponse(
                "XOF",
                "Africa/Abidjan",
                Instant.parse("2026-12-10T10:00:00Z"),
                new DashboardResponse.Sales(Instant.parse("2026-12-10T00:00:00Z"), 1, 5_000),
                new DashboardResponse.Sales(Instant.parse("2026-12-07T00:00:00Z"), 3, 12_000),
                new DashboardResponse.ToHandle(0, 0, 0, 0),
                new DashboardResponse.LowStock(0, List.of()));
        when(dashboard.get()).thenReturn(expected);

        assertThat(new MerchantDashboardController(dashboard).getDashboard(UUID.randomUUID()))
                .isSameAs(expected);
    }
}
