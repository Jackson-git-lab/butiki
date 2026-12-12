package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.ShopContext;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionOperations;

class StockReservationExpiryTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:20:00Z");

    private static final Object NOW_TS = Timestamp.from(NOW);
    private static final Object LIMIT = 2;

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CatalogStockReservations reservations = mock(CatalogStockReservations.class);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final StockProperties properties =
            new StockProperties(Duration.ofMinutes(15), new StockProperties.Expiry(true, Duration.ofSeconds(30), 2));
    private final StockReservationExpiry expiry = new StockReservationExpiry(
            jdbc,
            reservations,
            TransactionOperations.withoutTransaction(),
            Clock.fixed(NOW, ZoneOffset.UTC),
            meters,
            properties);

    private final UUID shopA = UUID.randomUUID();
    private final UUID shopB = UUID.randomUUID();
    private final UUID order1 = UUID.randomUUID();
    private final UUID order2 = UUID.randomUUID();
    private final UUID order3 = UUID.randomUUID();

    @Test
    void everyDueReservationIsExpiredInTheContextOfItsOwnShop() {
        List<UUID> shopsSeen = new ArrayList<>();
        when(reservations.expire(any(), any())).thenAnswer(call -> shopsSeen.add(ShopContext.require()));
        when(jdbc.queryForList(any(String.class), eq(NOW_TS), eq(LIMIT)))
                .thenReturn(List.of(row(shopA, order1), row(shopB, order2)))
                .thenReturn(List.of(row(shopA, order3)));

        int expired = expiry.expireDue();

        assertThat(expired).isEqualTo(3);
        assertThat(shopsSeen).containsExactly(shopA, shopB, shopA);
        verify(reservations).expire(order1, NOW);
        assertThat(meters.get("butiki.stock.reservations.expired").counter().count())
                .isEqualTo(3);
    }

    @Test
    void aReservationTakenByAnotherInstanceIsNotCounted() {
        when(reservations.expire(order1, NOW)).thenReturn(false);
        when(jdbc.queryForList(any(String.class), eq(NOW_TS), eq(LIMIT))).thenReturn(List.of(row(shopA, order1)));

        assertThat(expiry.expireDue()).isZero();
        verify(jdbc, times(1)).queryForList(any(String.class), eq(NOW_TS), eq(LIMIT));
        assertThat(meters.get("butiki.stock.reservations.expired").counter().count())
                .isZero();
    }

    @Test
    void aFailingReservationDoesNotStopTheOthers() {
        when(reservations.expire(order1, NOW)).thenThrow(new IllegalStateException("base indisponible"));
        when(reservations.expire(order2, NOW)).thenReturn(true);
        when(jdbc.queryForList(any(String.class), eq(NOW_TS), eq(LIMIT)))
                .thenReturn(List.of(row(shopA, order1), row(shopA, order2)));

        // Un lot incomplet : le passage s'arrête, le suivant reprendra la réservation en échec.
        assertThat(expiry.expireDue()).isEqualTo(1);
    }

    @Test
    void theScheduledRunNeverThrows() {
        when(jdbc.queryForList(any(String.class), eq(NOW_TS), eq(LIMIT)))
                .thenThrow(new IllegalStateException("base coupée"));

        expiry.run();

        verify(reservations, never()).expire(any(), any());
    }

    @Test
    void theOverdueGaugeCountsActiveReservationsPastTheirEnd() {
        when(jdbc.queryForObject(any(String.class), eq(Integer.class), any(Timestamp.class)))
                .thenReturn(4);

        assertThat(meters.get("butiki.stock.reservations.overdue").gauge().value())
                .isEqualTo(4.0);
        verify(jdbc).queryForObject(any(String.class), eq(Integer.class), eq(Timestamp.from(NOW.minusSeconds(60))));
    }

    private static Map<String, Object> row(UUID shopId, UUID orderId) {
        return Map.of("shop_id", shopId, "order_id", orderId);
    }
}
