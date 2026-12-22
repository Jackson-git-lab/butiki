package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.orders.StatsPeriod.Granularity;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class StatsCacheTest {

    private final UUID shop = UUID.randomUUID();
    private final StatsPeriod period =
            new StatsPeriod(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-07"), Granularity.DAY);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> values = mock();
    private final StatsCache cache = new StatsCache(redis, new StatsProperties(Duration.ofSeconds(60), 10, 5));

    private final StatsResponse response = new StatsResponse(
            "XOF",
            "Africa/Abidjan",
            Instant.parse("2026-12-08T10:00:00Z"),
            period.from(),
            period.to(),
            "DAY",
            new StatsResponse.SalesTotals(2, 20_000, 10_000),
            new StatsResponse.SalesTotals(0, 0, 0),
            LocalDate.parse("2026-11-24"),
            LocalDate.parse("2026-11-30"),
            null,
            null,
            List.of(new StatsResponse.SalesPoint(period.from(), 2, 20_000)),
            List.of(new StatsResponse.StatusShare(OrderStatus.PAID, 2)),
            new StatsResponse.PaymentRates(2, 0, 0, 10_000L),
            List.of(new StatsResponse.TopProduct(UUID.randomUUID(), "Pagne wax", 3, 15_000)),
            new DashboardResponse.LowStock(0, List.of()));

    StatsCacheTest() {
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void entriesAreKeyedByShopAndPeriodAndExpireAfterTheTtl() {
        cache.put(shop, period, response);

        verify(values)
                .set(
                        eq("commerce:stats:" + shop + ":2026-12-01:2026-12-07:DAY"),
                        org.mockito.ArgumentMatchers.contains("Pagne wax"),
                        eq(Duration.ofSeconds(60)));
    }

    @Test
    void readsBackWhatWasStored() {
        var captured = org.mockito.ArgumentCaptor.forClass(String.class);
        cache.put(shop, period, response);
        verify(values).set(anyString(), captured.capture(), eq(Duration.ofSeconds(60)));
        when(values.get(StatsCache.key(shop, period))).thenReturn(captured.getValue());

        assertThat(cache.get(shop, period)).contains(response);
    }

    @Test
    void aMissIsEmptyAndAnOutageIsNotAnError() {
        assertThat(cache.get(shop, period)).isEmpty();

        when(values.get(anyString())).thenThrow(new IllegalStateException("Valkey injoignable"));
        assertThat(cache.get(shop, period)).isEmpty();
        org.mockito.Mockito.doThrow(new IllegalStateException("Valkey injoignable"))
                .when(values)
                .set(anyString(), anyString(), eq(Duration.ofSeconds(60)));
        cache.put(shop, period, response);
    }
}
