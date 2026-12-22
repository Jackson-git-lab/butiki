package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.LowStockAlerts;
import ci.butiki.commerce.orders.StatsQueries.StatusRow;
import ci.butiki.commerce.orders.StatsResponse.SalesPoint;
import ci.butiki.commerce.orders.StatsResponse.SalesTotals;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MerchantStatsTest {

    private static final Instant NOW = Instant.parse("2026-12-10T23:30:00Z");

    private final UUID shopId = UUID.randomUUID();
    private final StatsQueries queries = mock(StatsQueries.class);
    private final StatsCache cache = mock(StatsCache.class);
    private final LowStockAlerts alerts = mock(LowStockAlerts.class);
    private final ShopCountries countries = mock(ShopCountries.class);
    private final MerchantStats stats = new MerchantStats(
            queries,
            cache,
            alerts,
            countries,
            new StatsProperties(Duration.ofSeconds(60), 10, 3),
            Clock.fixed(NOW, ZoneOffset.UTC));

    MerchantStatsTest() {
        when(alerts.lowStock(anyInt())).thenReturn(new LowStockAlerts.LowStock(0, List.of()));
        when(cache.get(any(), any())).thenReturn(Optional.empty());
        when(queries.totals(any(), any(), any())).thenReturn(new SalesTotals(0, 0, 0));
    }

    private StatsResponse get(Country country, Integer days) {
        when(countries.of(shopId)).thenReturn(country);
        return ShopContext.run(shopId, () -> stats.get(days, null, null, null));
    }

    @Test
    void periodIsCountedInTheShopTimeZoneAndComparedWithThePreviousOne() {
        // 23 h 30 UTC : déjà le 11 à Kampala (UTC+3).
        var weekStart = Instant.parse("2026-12-04T21:00:00Z");
        var weekEnd = Instant.parse("2026-12-11T21:00:00Z");
        var previousStart = Instant.parse("2026-11-27T21:00:00Z");
        when(queries.totals(shopId, weekStart, weekEnd)).thenReturn(new SalesTotals(4, 60_000, 15_000));
        when(queries.totals(shopId, previousStart, weekStart)).thenReturn(new SalesTotals(5, 40_000, 8_000));
        when(queries.series(eq(shopId), eq(weekStart), eq(weekEnd), any(), any()))
                .thenReturn(List.of(new SalesPoint(LocalDate.parse("2026-12-08"), 4, 60_000)));
        when(queries.statuses(shopId, weekStart, weekEnd)).thenReturn(List.of());
        when(queries.topProducts(shopId, weekStart, weekEnd, 10)).thenReturn(List.of());

        var response = get(Country.UG, 7);

        assertThat(response.currency()).isEqualTo("UGX");
        assertThat(response.timeZone()).isEqualTo("Africa/Kampala");
        assertThat(response.from()).isEqualTo(LocalDate.parse("2026-12-05"));
        assertThat(response.to()).isEqualTo(LocalDate.parse("2026-12-11"));
        assertThat(response.previousFrom()).isEqualTo(LocalDate.parse("2026-11-28"));
        assertThat(response.revenueChangeBps()).isEqualTo(5_000);
        assertThat(response.orderCountChangeBps()).isEqualTo(-2_000);
        assertThat(response.series()).hasSize(7);
        assertThat(response.series().get(3)).isEqualTo(new SalesPoint(LocalDate.parse("2026-12-08"), 4, 60_000));
        assertThat(response.series().get(0)).isEqualTo(new SalesPoint(LocalDate.parse("2026-12-05"), 0, 0));
        verify(cache).put(eq(shopId), any(), eq(response));
    }

    @Test
    void aCachedAnswerSkipsEveryQuery() {
        var cached = get(Country.CI, 7);
        when(cache.get(eq(shopId), any())).thenReturn(Optional.of(cached));

        var again = get(Country.CI, 7);

        assertThat(again).isSameAs(cached);
        verify(queries, org.mockito.Mockito.times(2)).totals(any(), any(), any());
    }

    @Test
    void noPreviousSalesMeansNoChangeRatherThanAnInfiniteOne() {
        when(queries.totals(any(), any(), any())).thenReturn(new SalesTotals(0, 0, 0));

        var response = get(Country.CI, null);

        assertThat(response.revenueChangeBps()).isNull();
        assertThat(response.orderCountChangeBps()).isNull();
        assertThat(response.totals().averageBasket()).isZero();
        assertThat(response.byStatus()).hasSize(OrderStatus.values().length).allMatch(s -> s.count() == 0);
        assertThat(response.onlinePayments().paidRateBps()).isNull();
    }

    @Test
    void anInvalidPeriodIsRejectedBeforeAnyQuery() {
        when(countries.of(shopId)).thenReturn(Country.CI);

        assertThatThrownBy(() -> ShopContext.run(shopId, () -> stats.get(12, null, null, null)))
                .isInstanceOf(StatsRejectedException.class);
        verify(queries, never()).totals(any(), any(), any());
    }

    @Test
    void onlinePaymentsIgnoreCashOnDeliveryAndCountRefundsAsPaid() {
        var payments = MerchantStats.onlinePayments(List.of(
                new StatusRow(OrderStatus.PAID, false, 3),
                new StatusRow(OrderStatus.REFUNDED, false, 1),
                new StatusRow(OrderStatus.CANCELLED, false, 4),
                new StatusRow(OrderStatus.PENDING_PAYMENT, false, 2),
                new StatusRow(OrderStatus.CANCELLED, true, 9),
                new StatusRow(OrderStatus.DELIVERED, true, 9)));

        assertThat(payments.paid()).isEqualTo(4);
        assertThat(payments.abandoned()).isEqualTo(4);
        assertThat(payments.pending()).isEqualTo(2);
        assertThat(payments.paidRateBps()).isEqualTo(5_000);
    }

    @Test
    void statusesAreAddedUpAcrossPaymentMethods() {
        var shares = MerchantStats.byStatus(
                List.of(new StatusRow(OrderStatus.PAID, false, 3), new StatusRow(OrderStatus.PAID, true, 2)));

        assertThat(shares)
                .filteredOn(s -> s.status() == OrderStatus.PAID)
                .singleElement()
                .satisfies(s -> assertThat(s.count()).isEqualTo(5));
    }
}
