package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.StockReservations;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

class MerchantOrdersTest {

    private final OrderRepository repository = mock(OrderRepository.class);
    private final OrderEventRepository outbox = mock(OrderEventRepository.class);
    private final StockReservations stock = mock(StockReservations.class);
    private final Orders orders = new Orders(
            repository,
            outbox,
            stock,
            Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC),
            new OnlinePaymentProperties(Map.of(), "cle", "butiki.ci"),
            mock(PromoRedemptions.class),
            mock(CustomerRegistry.class),
            mock(ShopDirectory.class));
    private final BlockedPhones blockedPhones = mock(BlockedPhones.class);
    private final MerchantOrders merchant = new MerchantOrders(orders, repository, blockedPhones);
    private final UUID shopId = UUID.randomUUID();

    @Test
    void theMerchantWalksTheOrderToDeliveryAndTheHistoryKeepsIt() {
        Order order = stored(PaymentMethod.CASH_ON_DELIVERY);

        var preparing = change(order, OrderStatus.PREPARING);
        assertThat(preparing.nextStatuses()).containsExactlyInAnyOrder(OrderStatus.SHIPPED, OrderStatus.CANCELLED);
        change(order, OrderStatus.SHIPPED);
        var delivered = change(order, OrderStatus.DELIVERED);

        assertThat(delivered.status()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(delivered.nextStatuses()).isEmpty();
        assertThat(delivered.history())
                .extracting(OrderDetail.Change::to)
                .containsExactly(
                        OrderStatus.PENDING_PAYMENT, OrderStatus.PREPARING, OrderStatus.SHIPPED, OrderStatus.DELIVERED);
        assertThat(delivered.history().get(1).actor()).isEqualTo(Actor.MERCHANT);
        verify(stock).consume(order.getId());
    }

    @Test
    void askingForTheStatusAlreadyReachedChangesNothing() {
        Order order = stored(PaymentMethod.CASH_ON_DELIVERY);
        change(order, OrderStatus.PREPARING);
        clearInvocations(outbox);

        var again = change(order, OrderStatus.PREPARING);

        assertThat(again.status()).isEqualTo(OrderStatus.PREPARING);
        assertThat(again.history()).hasSize(2);
        verify(outbox, never()).save(any());
    }

    @Test
    void cancellingGivesTheStockBackWithTheMerchantReason() {
        Order order = stored(PaymentMethod.CASH_ON_DELIVERY);
        change(order, OrderStatus.PREPARING);
        clearInvocations(outbox);

        var cancelled = change(order, OrderStatus.CANCELLED);

        assertThat(cancelled.history().get(2).reason()).isEqualTo("MERCHANT");
        verify(stock).release(order.getId());
        ArgumentCaptor<OrderEvent> event = ArgumentCaptor.forClass(OrderEvent.class);
        verify(outbox).save(event.capture());
        assertThat(event.getValue().getType()).isEqualTo(Orders.ORDER_CANCELLED);
        // Annulée puis redemandée : toujours rien de plus.
        change(order, OrderStatus.CANCELLED);
        verify(outbox).save(any());
    }

    @Test
    void forbiddenTransitionsAreRefusedAndNothingChanges() {
        Order order = stored(PaymentMethod.CASH_ON_DELIVERY);

        assertThatThrownBy(() -> change(order, OrderStatus.DELIVERED)).isInstanceOf(IllegalTransitionException.class);
        assertThatThrownBy(() -> change(order, OrderStatus.PAID)).isInstanceOf(IllegalTransitionException.class);
        assertThatThrownBy(() -> change(order, OrderStatus.REFUNDED)).isInstanceOf(IllegalTransitionException.class);
        change(order, OrderStatus.CANCELLED);
        assertThatThrownBy(() -> change(order, OrderStatus.PREPARING)).isInstanceOf(IllegalTransitionException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void theMerchantCannotMarkAnOnlineOrderPaid() {
        Order order = stored(PaymentMethod.WAVE);

        assertThatThrownBy(() -> change(order, OrderStatus.PAID)).isInstanceOf(IllegalTransitionException.class);
        assertThatThrownBy(() -> change(order, OrderStatus.PREPARING)).isInstanceOf(IllegalTransitionException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    }

    @Test
    void unknownOrder() {
        assertThatThrownBy(() -> ShopContext.run(shopId, () -> merchant.get(UUID.randomUUID())))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void listingFiltersByStatusAndClampsThePage() {
        Order order = stored(PaymentMethod.CASH_ON_DELIVERY);
        when(repository.findByStatus(any(), any(Pageable.class)))
                .thenAnswer(call -> new PageImpl<>(List.of(order), call.getArgument(1), 1));
        when(repository.findAll(any(Pageable.class)))
                .thenAnswer(call -> (Page<Order>) new PageImpl<>(List.of(order), call.getArgument(0), 1));

        OrderPage filtered = merchant.list(OrderStatus.PENDING_PAYMENT, -3, 1_000);
        OrderPage all = merchant.list(null, 0, 20);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findByStatus(any(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(filtered.items()).hasSize(1);
        assertThat(filtered.items().get(0).itemCount()).isEqualTo(3);
        assertThat(filtered.items().get(0).totalAmount()).isEqualTo(13_500L);
        assertThat(all.totalItems()).isEqualTo(1);
    }

    private OrderDetail change(Order order, OrderStatus target) {
        return ShopContext.run(shopId, () -> merchant.changeStatus(order.getId(), target));
    }

    private Order stored(PaymentMethod method) {
        var request = new NewOrder(
                "1001",
                method,
                new Customer(null, "+2250700000001", "Awa"),
                List.of(
                        new OrderLine(UUID.randomUUID(), null, "Pagne wax", null, 2, 5_000),
                        new OrderLine(UUID.randomUUID(), UUID.randomUUID(), "Foulard", "Rouge", 1, 2_000)),
                1_500,
                Currency.getInstance("XOF"));
        Order order = ShopContext.run(shopId, () -> orders.place(request));
        when(repository.findById(new OrderKey(shopId, order.getId()))).thenReturn(Optional.of(order));
        clearInvocations(outbox);
        return order;
    }
}
