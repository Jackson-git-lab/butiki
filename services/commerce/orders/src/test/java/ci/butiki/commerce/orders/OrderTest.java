package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final Customer CUSTOMER = new Customer(null, "+2250700000001", "Awa");

    @Test
    void newOrderWaitsForPaymentAndComputesItsTotals() {
        Order order = order(PaymentMethod.WAVE);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(order.getSubtotalAmount()).isEqualTo(2 * 5_000 + 12_000);
        assertThat(order.getDeliveryAmount()).isEqualTo(1_500);
        assertThat(order.getTotalAmount()).isEqualTo(23_500);
        assertThat(order.getCurrency()).isEqualTo("XOF");
        assertThat(order.getHistory()).singleElement().satisfies(change -> {
            assertThat(change.getFromStatus()).isNull();
            assertThat(change.getToStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
            assertThat(change.getChangedAt()).isEqualTo(NOW);
        });
    }

    @Test
    void eachStatusChangeIsAppendedToTheHistory() {
        Order order = order(PaymentMethod.WAVE);

        order.changeStatus(OrderStatus.PAID, Actor.SYSTEM, null, NOW.plusSeconds(60));
        order.changeStatus(OrderStatus.PREPARING, Actor.MERCHANT, null, NOW.plusSeconds(120));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PREPARING);
        assertThat(order.getHistory())
                .extracting(StatusChange::getFromStatus, StatusChange::getToStatus, StatusChange::getActor)
                .containsExactly(
                        tuple(null, OrderStatus.PENDING_PAYMENT, Actor.CUSTOMER),
                        tuple(OrderStatus.PENDING_PAYMENT, OrderStatus.PAID, Actor.SYSTEM),
                        tuple(OrderStatus.PAID, OrderStatus.PREPARING, Actor.MERCHANT));
    }

    @Test
    void forbiddenTransitionChangesNothing() {
        Order order = order(PaymentMethod.WAVE);

        assertThatThrownBy(() -> order.changeStatus(OrderStatus.SHIPPED, Actor.MERCHANT, null, NOW))
                .isInstanceOf(IllegalTransitionException.class)
                .satisfies(e -> {
                    IllegalTransitionException error = (IllegalTransitionException) e;
                    assertThat(error.getFrom()).isEqualTo(OrderStatus.PENDING_PAYMENT);
                    assertThat(error.getTo()).isEqualTo(OrderStatus.SHIPPED);
                });
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(order.getHistory()).hasSize(1);
    }

    @Test
    void cashOnDeliveryGoesStraightToPreparation() {
        Order order = order(PaymentMethod.CASH_ON_DELIVERY);

        order.changeStatus(OrderStatus.PREPARING, Actor.MERCHANT, null, NOW);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PREPARING);
    }

    @Test
    void rejectsAnEmptyOrderAndAnInvalidPhone() {
        assertThatThrownBy(() -> new Order(UUID.randomUUID(), "1001", PaymentMethod.WAVE, CUSTOMER, List.of(), 0, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Customer(null, "0700000001", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OrderLine(UUID.randomUUID(), null, "Pagne", null, 0, 1_000))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Order order(PaymentMethod method) {
        List<OrderLine> lines = List.of(
                new OrderLine(UUID.randomUUID(), null, "Pagne wax", null, 2, 5_000),
                new OrderLine(UUID.randomUUID(), UUID.randomUUID(), "Sac en raphia", "Grand", 1, 12_000));
        return new Order(UUID.randomUUID(), "1001", method, CUSTOMER, lines, 1_500, NOW);
    }
}
