package ci.butiki.commerce.orders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.StockReservationExpired;
import java.util.Currency;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExpiredReservationCancellationTest {

    private final UUID shopId = UUID.randomUUID();
    private final Orders orders = mock(Orders.class);
    private final ExpiredReservationCancellation cancellation = new ExpiredReservationCancellation(orders);

    @Test
    void anUnpaidOrderIsCancelledAsExpired() {
        Order order = order();
        when(orders.get(order.getId())).thenReturn(order);

        cancellation.on(new StockReservationExpired(shopId, order.getId()));

        verify(orders).cancel(order.getId(), CancellationReason.PAYMENT_EXPIRED, Actor.SYSTEM);
    }

    @Test
    void anOrderPaidInTheMeantimeIsLeftAlone() {
        Order order = order();
        order.changeStatus(OrderStatus.PAID, Actor.SYSTEM, null, java.time.Instant.now());
        when(orders.get(order.getId())).thenReturn(order);

        cancellation.on(new StockReservationExpired(shopId, order.getId()));

        verify(orders, never()).cancel(any(), any(), any());
    }

    @Test
    void aMissingOrderIsIgnored() {
        UUID orderId = UUID.randomUUID();
        when(orders.get(orderId)).thenThrow(new NoSuchElementException());

        cancellation.on(new StockReservationExpired(shopId, orderId));

        verify(orders, never()).cancel(any(), any(), any());
    }

    private Order order() {
        return new Order(
                shopId,
                "1001",
                PaymentMethod.WAVE,
                new Customer(null, "+2250700000001", "Awa"),
                List.of(new OrderLine(UUID.randomUUID(), null, "Pagne wax", null, 1, 5_000)),
                0,
                Currency.getInstance("XOF"),
                null,
                false,
                UUID.randomUUID(),
                "h",
                java.time.Instant.now());
    }
}
