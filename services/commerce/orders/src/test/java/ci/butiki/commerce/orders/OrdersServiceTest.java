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
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopProfile;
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

class OrdersServiceTest {

    private final OrderRepository repository = mock(OrderRepository.class);
    private final OrderEventRepository outbox = mock(OrderEventRepository.class);
    private final StockReservations stock = mock(StockReservations.class);
    private final Orders orders =
            new Orders(repository, outbox, stock, Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC));
    private final UUID shopId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();

    @Test
    void placingAnOrderWritesTheCreatedEvent() {
        Order order = ShopContext.run(shopId, () -> orders.place(request(PaymentMethod.WAVE)));

        verify(repository).save(order);
        OrderEvent event = savedEvent();
        assertThat(event.getType()).isEqualTo(Orders.ORDER_CREATED);
        Map<String, Object> data = event.getPayload();
        assertThat(data)
                .containsEntry("orderId", order.getId().toString())
                .containsEntry("orderNumber", "1001")
                .containsEntry("totalAmount", 13_500L)
                .containsEntry("currency", "XOF")
                .containsEntry("paymentMethod", "WAVE");
        assertThat(data.get("customer"))
                .isEqualTo(Map.of("accountId", accountId.toString(), "phone", "+2250700000001", "name", "Awa"));
        assertThat((List<?>) data.get("lines")).hasSize(2);
        assertThat(((List<?>) data.get("lines")).get(1))
                .isEqualTo(Map.of(
                        "productId",
                        order.getLines().get(1).getProductId().toString(),
                        "variantId",
                        variantId.toString(),
                        "quantity",
                        1,
                        "unitPriceAmount",
                        2_000L));
        assertThat(order.getShopId()).isEqualTo(shopId);
        assertThat(order.getCustomer().accountId()).isEqualTo(accountId);
        assertThat(order.getLines().get(1).getVariantLabel()).isEqualTo("Rouge");
        assertThat(order.getLines().get(0).getProductName()).isEqualTo("Pagne wax");
    }

    @Test
    void theCreatedEventCarriesTheShopAndTheDeliveryButNotTheLandmark() {
        var address = DeliveryAddress.home("Cocody", "Riviera 2", "portail bleu", "Abidjan Nord", "2 h");
        var request = new NewOrder(
                "1001",
                PaymentMethod.CASH_ON_DELIVERY,
                new Customer(null, "+2250700000001", "Awa"),
                List.of(new OrderLine(UUID.randomUUID(), null, "Pagne wax", null, 1, 5_000)),
                1_500,
                Currency.getInstance("XOF"),
                address,
                false,
                UUID.randomUUID(),
                "empreinte",
                new ShopProfile("Chez Awa", "chez-awa", Country.SN, "+221771234567"));

        ShopContext.run(shopId, () -> orders.place(request));

        Map<String, Object> data = savedEvent().getPayload();
        assertThat(data)
                .containsEntry("shopName", "Chez Awa")
                .containsEntry("shopSlug", "chez-awa")
                .containsEntry("shopCountry", "SN")
                .containsEntry("merchant", Map.of("phone", "+221771234567"))
                .containsEntry("createdAt", "2026-12-10T10:00:00Z")
                .containsEntry("totalAmount", 6_500L);
        assertThat(data.get("delivery"))
                .isEqualTo(Map.of("method", "HOME", "area", "Cocody", "district", "Riviera 2", "feeAmount", 1_500L));
        assertThat(data.toString()).doesNotContain("portail bleu");
        verify(repository).flush();
    }

    @Test
    void payingAnOrderWritesThePaidEvent() {
        Order order = stored(PaymentMethod.WAVE);

        ShopContext.run(shopId, () -> orders.changeStatus(order.getId(), OrderStatus.PAID, Actor.SYSTEM));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(savedEvent().getType()).isEqualTo(Orders.ORDER_PAID);
        assertThat(order.getHistory().get(1).getReason()).isNull();
    }

    @Test
    void eachProgressStepWritesItsEvent() {
        Order order = stored(PaymentMethod.CASH_ON_DELIVERY);

        for (var step : List.of(
                Map.entry(OrderStatus.PREPARING, Orders.ORDER_PREPARING),
                Map.entry(OrderStatus.SHIPPED, Orders.ORDER_SHIPPED),
                Map.entry(OrderStatus.DELIVERED, Orders.ORDER_DELIVERED))) {
            clearInvocations(outbox);
            ShopContext.run(shopId, () -> orders.changeStatus(order.getId(), step.getKey(), Actor.MERCHANT));

            OrderEvent event = savedEvent();
            assertThat(event.getType()).isEqualTo(step.getValue());
            assertThat(event.getPayload())
                    .containsOnly(Map.entry("orderId", order.getId().toString()), Map.entry("orderNumber", "1001"));
        }
    }

    @Test
    void cancellationGoesThroughCancelWithAReason() {
        Order order = stored(PaymentMethod.WAVE);

        assertThatThrownBy(() -> ShopContext.run(
                        shopId, () -> orders.changeStatus(order.getId(), OrderStatus.CANCELLED, Actor.MERCHANT)))
                .isInstanceOf(IllegalArgumentException.class);

        ShopContext.run(shopId, () -> orders.cancel(order.getId(), CancellationReason.PAYMENT_EXPIRED, Actor.SYSTEM));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getHistory().getLast().getReason()).isEqualTo("PAYMENT_EXPIRED");
        OrderEvent event = savedEvent();
        assertThat(event.getType()).isEqualTo(Orders.ORDER_CANCELLED);
        assertThat(event.getPayload()).containsEntry("reason", "PAYMENT_EXPIRED");
    }

    @Test
    void cancellingGivesTheReservedStockBack() {
        Order order = stored(PaymentMethod.CASH_ON_DELIVERY);

        ShopContext.run(shopId, () -> orders.cancel(order.getId(), CancellationReason.CUSTOMER, Actor.CUSTOMER));

        verify(stock).release(order.getId());
    }

    @Test
    void deliveringConsumesTheReservationAndOtherStepsDoNot() {
        Order order = stored(PaymentMethod.CASH_ON_DELIVERY);

        ShopContext.run(shopId, () -> orders.changeStatus(order.getId(), OrderStatus.PREPARING, Actor.MERCHANT));
        ShopContext.run(shopId, () -> orders.changeStatus(order.getId(), OrderStatus.SHIPPED, Actor.MERCHANT));
        verify(stock, never()).consume(any());

        ShopContext.run(shopId, () -> orders.changeStatus(order.getId(), OrderStatus.DELIVERED, Actor.MERCHANT));
        verify(stock).consume(order.getId());
    }

    @Test
    void unknownOrder() {
        when(repository.findById(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ShopContext.run(shopId, () -> orders.get(UUID.randomUUID())))
                .isInstanceOf(NoSuchElementException.class);
    }

    private Order stored(PaymentMethod method) {
        Order order = ShopContext.run(shopId, () -> orders.place(request(method)));
        when(repository.findById(new OrderKey(shopId, order.getId()))).thenReturn(Optional.of(order));
        clearInvocations(outbox);
        return order;
    }

    private OrderEvent savedEvent() {
        ArgumentCaptor<OrderEvent> captor = ArgumentCaptor.forClass(OrderEvent.class);
        verify(outbox).save(captor.capture());
        assertThat(captor.getValue().getId()).isNotNull();
        return captor.getValue();
    }

    private NewOrder request(PaymentMethod method) {
        return new NewOrder(
                "1001",
                method,
                new Customer(accountId, "+2250700000001", "Awa"),
                List.of(
                        new OrderLine(UUID.randomUUID(), null, "Pagne wax", null, 2, 5_000),
                        new OrderLine(UUID.randomUUID(), variantId, "Foulard", "Rouge", 1, 2_000)),
                1_500,
                Currency.getInstance("XOF"));
    }
}
