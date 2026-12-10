package ci.butiki.commerce.orders;

import static ci.butiki.commerce.orders.OrderStatus.CANCELLED;
import static ci.butiki.commerce.orders.OrderStatus.DELIVERED;
import static ci.butiki.commerce.orders.OrderStatus.PAID;
import static ci.butiki.commerce.orders.OrderStatus.PENDING_PAYMENT;
import static ci.butiki.commerce.orders.OrderStatus.PREPARING;
import static ci.butiki.commerce.orders.OrderStatus.REFUNDED;
import static ci.butiki.commerce.orders.OrderStatus.SHIPPED;
import static ci.butiki.commerce.orders.PaymentMethod.CASH_ON_DELIVERY;
import static ci.butiki.commerce.orders.PaymentMethod.WAVE;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class OrderStatusTest {

    @ParameterizedTest(name = "{0} → {1} ({2}) : {3}")
    @CsvSource({
        // Paiement en ligne
        "PENDING_PAYMENT, PAID,      WAVE, true",
        "PENDING_PAYMENT, CANCELLED, WAVE, true",
        "PENDING_PAYMENT, PREPARING, WAVE, false",
        "PAID,            PREPARING, WAVE, true",
        "PAID,            REFUNDED,  WAVE, true",
        "PAID,            CANCELLED, WAVE, false",
        "PREPARING,       SHIPPED,   WAVE, true",
        "PREPARING,       CANCELLED, WAVE, false",
        "SHIPPED,         DELIVERED, WAVE, true",
        "SHIPPED,         REFUNDED,  CARD, true",
        "DELIVERED,       REFUNDED,  WAVE, true",
        "DELIVERED,       SHIPPED,   WAVE, false",
        // Paiement à la livraison
        "PENDING_PAYMENT, PREPARING, CASH_ON_DELIVERY, true",
        "PENDING_PAYMENT, PAID,      CASH_ON_DELIVERY, false",
        "PREPARING,       CANCELLED, CASH_ON_DELIVERY, true",
        "SHIPPED,         CANCELLED, CASH_ON_DELIVERY, true",
        "SHIPPED,         REFUNDED,  CASH_ON_DELIVERY, false",
        "DELIVERED,       REFUNDED,  CASH_ON_DELIVERY, true",
    })
    void transitions(OrderStatus from, OrderStatus to, PaymentMethod method, boolean allowed) {
        assertThat(from.canBecome(to, method)).isEqualTo(allowed);
    }

    @ParameterizedTest
    @EnumSource(PaymentMethod.class)
    void cancelledAndRefundedAreFinal(PaymentMethod method) {
        assertThat(CANCELLED.next(method)).isEmpty();
        assertThat(REFUNDED.next(method)).isEmpty();
        assertThat(EnumSet.allOf(OrderStatus.class).stream().filter(OrderStatus::isFinal))
                .containsExactlyInAnyOrder(CANCELLED, REFUNDED);
    }

    @ParameterizedTest
    @EnumSource(PaymentMethod.class)
    void noStatusLeadsBackToItselfOrToPendingPayment(PaymentMethod method) {
        for (OrderStatus status : OrderStatus.values()) {
            assertThat(status.next(method)).doesNotContain(status, PENDING_PAYMENT);
        }
    }

    @Test
    void everyStatusIsReachableFromPendingPayment() {
        EnumSet<OrderStatus> reached = EnumSet.of(PENDING_PAYMENT);
        for (PaymentMethod method : PaymentMethod.values()) {
            boolean grew = true;
            while (grew) {
                EnumSet<OrderStatus> next = EnumSet.copyOf(reached);
                reached.forEach(status -> next.addAll(status.next(method)));
                grew = next.size() > reached.size();
                reached = next;
            }
        }
        assertThat(reached).containsExactlyInAnyOrder(OrderStatus.values());
        assertThat(PAID.canBecome(PREPARING, WAVE)).isTrue();
        assertThat(PREPARING.canBecome(SHIPPED, CASH_ON_DELIVERY)).isTrue();
        assertThat(SHIPPED.canBecome(DELIVERED, CASH_ON_DELIVERY)).isTrue();
    }
}
