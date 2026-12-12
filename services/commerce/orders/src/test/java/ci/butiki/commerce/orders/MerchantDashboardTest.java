package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.LowStockAlerts;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MerchantDashboardTest {

    private static final Instant NOW = Instant.parse("2026-12-07T22:30:00Z");

    private final UUID shopId = UUID.randomUUID();
    private final OrderRepository orders = mock(OrderRepository.class);
    private final LowStockAlerts alerts = mock(LowStockAlerts.class);
    private final ShopCountries countries = mock(ShopCountries.class);
    private final MerchantDashboard dashboard = new MerchantDashboard(
            orders, alerts, countries, new DashboardProperties(3), Clock.fixed(NOW, ZoneOffset.UTC));

    private DashboardResponse get(Country country) {
        when(countries.of(shopId)).thenReturn(country);
        return ShopContext.run(shopId, dashboard::get);
    }

    @Test
    void salesAreCutInTheShopTimeZoneAndKeepTheShopCurrency() {
        when(orders.salesSince(Instant.parse("2026-12-07T21:00:00Z"), Instant.parse("2026-12-06T21:00:00Z")))
                .thenReturn(new SalesFigures(2, 15_000, 7, 98_500));
        when(orders.countToHandle()).thenReturn(List.of());
        when(alerts.lowStock(anyInt())).thenReturn(new LowStockAlerts.LowStock(0, List.of()));

        var response = get(Country.UG);

        assertThat(response.currency()).isEqualTo("UGX");
        assertThat(response.timeZone()).isEqualTo("Africa/Kampala");
        assertThat(response.generatedAt()).isEqualTo(NOW);
        assertThat(response.today())
                .isEqualTo(new DashboardResponse.Sales(Instant.parse("2026-12-07T21:00:00Z"), 2, 15_000));
        assertThat(response.week())
                .isEqualTo(new DashboardResponse.Sales(Instant.parse("2026-12-06T21:00:00Z"), 7, 98_500));
    }

    @Test
    void ordersToHandleAreCountedPerStatusAndMissingStatusesAreZero() {
        when(orders.salesSince(Instant.parse("2026-12-07T00:00:00Z"), Instant.parse("2026-12-07T00:00:00Z")))
                .thenReturn(new SalesFigures(0, 0, 0, 0));
        when(orders.countToHandle())
                .thenReturn(
                        List.of(new StatusCount(OrderStatus.PAID, 4), new StatusCount(OrderStatus.PENDING_PAYMENT, 2)));
        when(alerts.lowStock(anyInt())).thenReturn(new LowStockAlerts.LowStock(0, List.of()));

        var toHandle = get(Country.CI).toHandle();

        assertThat(toHandle).isEqualTo(new DashboardResponse.ToHandle(6, 2, 4, 0));
    }

    @Test
    void lowStockComesFromTheCatalogWithTheConfiguredNumberOfItems() {
        UUID productId = UUID.randomUUID();
        when(orders.salesSince(Instant.parse("2026-12-07T00:00:00Z"), Instant.parse("2026-12-07T00:00:00Z")))
                .thenReturn(new SalesFigures(0, 0, 0, 0));
        when(orders.countToHandle()).thenReturn(List.of());
        when(alerts.lowStock(3))
                .thenReturn(
                        new LowStockAlerts.LowStock(9, List.of(new LowStockAlerts.Item(productId, "Pagne wax", 0, 5))));

        var lowStock = get(Country.CI).lowStock();

        assertThat(lowStock.total()).isEqualTo(9);
        assertThat(lowStock.items())
                .containsExactly(new DashboardResponse.LowStockProduct(productId, "Pagne wax", 0, 5));
        verify(alerts).lowStock(3);
    }
}
