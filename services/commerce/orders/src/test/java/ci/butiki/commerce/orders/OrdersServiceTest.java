package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.StockReservations;
import ci.butiki.commerce.payment.OnlineCharge;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import ci.butiki.commerce.tenancy.ShopProfile;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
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
    private final PromoRedemptions promos = mock(PromoRedemptions.class);
    private final CustomerRegistry customers = mock(CustomerRegistry.class);
    private final ShopDirectory directory = mock(ShopDirectory.class);
    private final Orders orders = new Orders(
            repository,
            outbox,
            stock,
            Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC),
            new OnlinePaymentProperties(Map.of(), "cle", "butiki.ci"),
            promos,
            customers,
            directory);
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
    void theCreatedEventCarriesTheIpFingerprintOnlyWhenThereIsOne() {
        var fingerprint = new ClientIpFingerprint("cle-de-test-0123456789");
        ShopContext.run(shopId, () -> orders.place(withIpHash(fingerprint.of("203.0.113.7"))));
        assertThat(savedEvent().getPayload()).containsEntry("clientIpHash", fingerprint.of("203.0.113.7"));
        clearInvocations(outbox);

        ShopContext.run(shopId, () -> orders.place(withIpHash(null)));
        assertThat(savedEvent().getPayload()).doesNotContainKey("clientIpHash");
    }

    private NewOrder withIpHash(String hash) {
        NewOrder base = request(PaymentMethod.WAVE);
        return new NewOrder(
                base.number(),
                base.paymentMethod(),
                base.customer(),
                base.lines(),
                base.deliveryAmount(),
                base.currency(),
                null,
                false,
                null,
                null,
                null,
                null,
                0,
                null,
                hash);
    }

    @Test
    void placingAnOrderAttachesItToTheReconciledCustomer() {
        UUID customerId = UUID.randomUUID();
        when(customers.reconcile(any(), any(), any(), anyBoolean(), any(), any()))
                .thenReturn(customerId);

        Order order = ShopContext.run(shopId, () -> orders.place(request(PaymentMethod.WAVE)));

        assertThat(order.getShopCustomerId()).isEqualTo(customerId);
        verify(customers)
                .reconcile(order.getCustomer(), null, "XOF", false, null, Instant.parse("2026-12-10T10:00:00Z"));
        verify(customers).rememberAddress(customerId, null);
        verify(customers).refreshStats(order);
    }

    @Test
    void cancellingAnOrderRefreshesTheCustomerCounters() {
        Order order = stored(PaymentMethod.CASH_ON_DELIVERY);
        clearInvocations(customers);

        ShopContext.run(shopId, () -> orders.cancel(order.getId(), CancellationReason.MERCHANT, Actor.MERCHANT));

        verify(customers).refreshStats(order);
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
                new ShopProfile("Chez Awa", "chez-awa", Country.SN, "+221771234567", "awa@example.com"),
                null);

        ShopContext.run(shopId, () -> orders.place(request));

        Map<String, Object> data = savedEvent().getPayload();
        assertThat(data)
                .containsEntry("shopName", "Chez Awa")
                .containsEntry("shopSlug", "chez-awa")
                .containsEntry("shopCountry", "SN")
                .containsEntry("merchant", Map.of("phone", "+221771234567", "email", "awa@example.com"))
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
    void cancellingGivesThePromoCodeUseBack() {
        Order order = stored(PaymentMethod.CASH_ON_DELIVERY);

        ShopContext.run(shopId, () -> orders.cancel(order.getId(), CancellationReason.PAYMENT_EXPIRED, Actor.SYSTEM));

        verify(promos).release(order.getId());
    }

    @Test
    void aPaymentThatCannotBeAppliedDoesNotTakeTheUseBack() {
        declines(cancelled(CancellationReason.PAYMENT_EXPIRED), false, "STOCK_INSUFFICIENT");

        verify(promos, never()).resume(any());
    }

    @Test
    void aLatePaymentTakesThePromoCodeUseBack() {
        Order order = cancelled(CancellationReason.PAYMENT_EXPIRED);

        confirm(payment(order, UUID.randomUUID()), true);

        verify(promos).resume(order.getId());
    }

    @Test
    void anOrderWithADiscountPublishesItAndNeverDiscountsTheDelivery() {
        var request = new NewOrder(
                "1002",
                PaymentMethod.CASH_ON_DELIVERY,
                new Customer(null, "+2250700000001", "Awa"),
                List.of(new OrderLine(UUID.randomUUID(), null, "Pagne wax", null, 2, 5_000)),
                1_500,
                Currency.getInstance("XOF"),
                null,
                false,
                null,
                null,
                null,
                null,
                1_000,
                "DIX");

        Order order = ShopContext.run(shopId, () -> orders.place(request));

        assertThat(order.getSubtotalAmount()).isEqualTo(10_000);
        assertThat(order.getDiscountAmount()).isEqualTo(1_000);
        assertThat(order.getDeliveryAmount()).isEqualTo(1_500);
        assertThat(order.getTotalAmount()).isEqualTo(10_500);
        assertThat(order.getPayableAmount()).isEqualTo(10_500);
        assertThat(savedEvent().getPayload())
                .containsEntry("totalAmount", 10_500L)
                .containsEntry("discountAmount", 1_000L)
                .containsEntry("promoCode", "DIX");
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
    void aConfirmedPaymentPaysTheOrderAndTakesTheStockOnce() {
        Order order = stored(PaymentMethod.WAVE);
        var payment = payment(order, UUID.randomUUID());

        confirm(payment, true);
        confirm(payment, true);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(order.getPaymentId()).isEqualTo(payment.paymentId());
        assertThat(order.isPaidLate()).isFalse();
        assertThat(savedEvent().getType()).isEqualTo(Orders.ORDER_PAID);
        verify(stock).consume(order.getId());
    }

    @Test
    void aLatePaymentTakesTheStockAgain() {
        Order order = cancelled(CancellationReason.PAYMENT_EXPIRED);

        confirm(payment(order, UUID.randomUUID()), true);

        verify(stock).retake(order.getId());
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        assertThat(order.isPaidLate()).isTrue();
        assertThat(order.getHistory().getLast().getFromStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(savedEvent().getType()).isEqualTo(Orders.ORDER_PAID);
    }

    @Test
    void aPaymentThatCannotBeAppliedIsDeclined() {
        declines(cancelled(CancellationReason.PAYMENT_EXPIRED), false, "STOCK_INSUFFICIENT");
        declines(cancelled(CancellationReason.MERCHANT), true, "ORDER_CANCELLED");
        Order paid = stored(PaymentMethod.WAVE);
        confirm(payment(paid, UUID.randomUUID()), true);
        UUID first = paid.getPaymentId();
        clearInvocations(outbox);

        declines(paid, true, "ALREADY_PAID");

        assertThat(paid.getPaymentId()).isEqualTo(first);
    }

    @Test
    void anIncoherentPaymentIsRefused() {
        Order order = stored(PaymentMethod.WAVE);
        Order cash = stored(PaymentMethod.CASH_ON_DELIVERY);

        for (var payment : List.of(
                new ConfirmedPayment(UUID.randomUUID(), order.getId(), 1, "XOF", false),
                new ConfirmedPayment(UUID.randomUUID(), order.getId(), order.getTotalAmount(), "XAF", false),
                payment(cash, UUID.randomUUID()))) {
            assertThatThrownBy(() -> confirm(payment, true)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> order.resume(Instant.parse("2026-12-10T10:00:00Z")))
                .isInstanceOf(IllegalTransitionException.class);
    }

    private void declines(Order order, boolean retake, String reason) {
        OrderStatus before = order.getStatus();
        var payment = payment(order, UUID.randomUUID());

        confirm(payment, retake);

        assertThat(order.getStatus()).isEqualTo(before);
        OrderEvent event = savedEvent();
        assertThat(event.getType()).isEqualTo(Orders.ORDER_PAYMENT_DECLINED);
        assertThat(event.getPayload())
                .containsEntry("paymentId", payment.paymentId().toString())
                .containsEntry("amount", order.getTotalAmount())
                .containsEntry("reason", reason);
        clearInvocations(outbox);
    }

    private void confirm(ConfirmedPayment payment, boolean retake) {
        ShopContext.run(shopId, () -> {
            orders.confirmPayment(payment, retake);
            return null;
        });
    }

    private static ConfirmedPayment payment(Order order, UUID paymentId) {
        return new ConfirmedPayment(paymentId, order.getId(), order.getTotalAmount(), "XOF", false);
    }

    private Order cancelled(CancellationReason reason) {
        Order order = stored(PaymentMethod.WAVE);
        ShopContext.run(shopId, () -> orders.cancel(order.getId(), reason, Actor.SYSTEM));
        clearInvocations(outbox);
        return order;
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

    @Test
    void anOnlineOrderKeepsItsFeesAndAsksForThePayment() {
        Order order = new Order(
                shopId,
                "1001",
                PaymentMethod.WAVE,
                new Customer(null, "+2250700000001", "Awa"),
                List.of(new OrderLine(UUID.randomUUID(), null, "Pagne wax", null, 2, 5_000)),
                1_500,
                Currency.getInstance("XOF"),
                Instant.parse("2026-12-10T10:00:00Z"));
        assertThat(order.getPayableAmount()).isEqualTo(11_500);
        order.charge(new OnlineCharge(473, 11_973, 250, 150));

        orders.awaitPayment(
                order,
                Instant.parse("2026-12-10T10:15:00Z"),
                new ShopProfile("Chez Awa", "chez-awa", Country.CI, "+2250700000001", null));

        OrderEvent event = savedEvent();
        assertThat(event.getType()).isEqualTo(Orders.ORDER_AWAITING_PAYMENT);
        assertThat(event.getPayload())
                .containsEntry("orderId", order.getId().toString())
                .containsEntry("method", "WAVE")
                .containsEntry("merchantAmount", 11_500L)
                .containsEntry("feeAmount", 473L)
                .containsEntry("grossAmount", 11_973L)
                .containsEntry("collectionRateBps", 250)
                .containsEntry("payoutRateBps", 150)
                .containsEntry("expiresAt", "2026-12-10T10:15:00Z")
                .containsEntry("shopHost", "chez-awa.butiki.ci");
    }

    @Test
    void thePaymentReturnsToTheShopsOwnDomain() {
        Order order = stored(PaymentMethod.WAVE);
        order.charge(new OnlineCharge(100, order.getTotalAmount() + 100, 250, 150));
        when(directory.primaryHostOf(shopId)).thenReturn(Optional.of("www.chez-awa.com"));

        orders.awaitPayment(
                order,
                Instant.parse("2026-12-10T10:15:00Z"),
                new ShopProfile("Chez Awa", "chez-awa", Country.CI, "+2250700000001", null));

        assertThat(savedEvent().getPayload()).containsEntry("shopHost", "www.chez-awa.com");
    }

    @Test
    void feesAreRefusedOnACashOrderOrWhenTheyDoNotAddUp() {
        var cash = new Order(
                shopId,
                "1001",
                PaymentMethod.CASH_ON_DELIVERY,
                new Customer(null, "+2250700000001", "Awa"),
                List.of(new OrderLine(UUID.randomUUID(), null, "Pagne wax", null, 1, 5_000)),
                0,
                Currency.getInstance("XOF"),
                Instant.parse("2026-12-10T10:00:00Z"));

        assertThatThrownBy(() -> cash.charge(new OnlineCharge(200, 5_200, 250, 150)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refundingFromTheStoreMarksTheOrderAndAsksPaymentsOnce() {
        Order order = paidOrder();
        UUID paymentId = order.getPaymentId();

        var refunded = refund(order, new RefundRequest(RefundMode.TRANSFER_FROM_STORE, null, null));
        refund(order, new RefundRequest(RefundMode.TRANSFER_FROM_STORE, null, null));

        assertThat(refunded.getStatus()).isEqualTo(OrderStatus.REFUNDED);
        OrderEvent event = savedEvent();
        assertThat(event.getType()).isEqualTo(Orders.ORDER_REFUNDED);
        assertThat(event.getPayload())
                .containsEntry("mode", "TRANSFER_FROM_STORE")
                .containsEntry("paymentId", paymentId.toString())
                .containsEntry("totalAmount", order.getTotalAmount())
                .doesNotContainKeys("amount", "declaredOn");
    }

    @Test
    void aDeclaredRefundCarriesAmountAndDate() {
        Order order = paidOrder();

        refund(order, new RefundRequest(RefundMode.DECLARED_BY_MERCHANT, 5_000L, LocalDate.parse("2026-12-09")));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REFUNDED);
        assertThat(savedEvent().getPayload())
                .containsEntry("mode", "DECLARED_BY_MERCHANT")
                .containsEntry("amount", 5_000L)
                .containsEntry("declaredOn", "2026-12-09");
    }

    @Test
    void anIncoherentRefundIsRefusedAndChangesNothing() {
        Order order = paidOrder();
        Order cash = stored(PaymentMethod.CASH_ON_DELIVERY);
        var tooMuch = new RefundRequest(
                RefundMode.DECLARED_BY_MERCHANT, order.getTotalAmount() + 1, LocalDate.parse("2026-12-09"));
        var future = new RefundRequest(RefundMode.DECLARED_BY_MERCHANT, 100L, LocalDate.parse("2026-12-11"));

        assertThatThrownBy(() -> refund(order, tooMuch)).isInstanceOf(RefundRejectedException.class);
        assertThatThrownBy(() -> refund(order, future)).isInstanceOf(RefundRejectedException.class);
        assertThatThrownBy(() -> refund(order, new RefundRequest(RefundMode.DECLARED_BY_MERCHANT, 100L, null)))
                .isInstanceOf(RefundRejectedException.class);
        // Le montant d'un remboursement par le magasin n'est jamais choisi, et sans paiement en ligne il n'y a rien à
        // rendre.
        assertThatThrownBy(() -> refund(order, new RefundRequest(RefundMode.TRANSFER_FROM_STORE, 100L, null)))
                .isInstanceOf(RefundRejectedException.class);
        assertThatThrownBy(() -> refund(cash, new RefundRequest(RefundMode.TRANSFER_FROM_STORE, null, null)))
                .isInstanceOf(RefundRejectedException.class);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        verify(outbox, never()).save(any());
    }

    @Test
    void anOrderThatIsNotPaidCannotBeRefunded() {
        Order pending = stored(PaymentMethod.WAVE);

        assertThatThrownBy(() -> refund(
                        pending,
                        new RefundRequest(RefundMode.DECLARED_BY_MERCHANT, 100L, LocalDate.parse("2026-12-09"))))
                .isInstanceOf(IllegalTransitionException.class);
        verify(outbox, never()).save(any());
    }

    @Test
    void thePaidEventNamesTheRetainedPayment() {
        Order order = stored(PaymentMethod.WAVE);
        UUID paymentId = UUID.randomUUID();
        clearInvocations(outbox);

        confirm(payment(order, paymentId), true);

        assertThat(savedEvent().getPayload()).containsEntry("paymentId", paymentId.toString());
    }

    @Test
    void aRefundAskedFromTheStoreCanStillBeDeclared() {
        Order order = paidOrder();
        refund(order, new RefundRequest(RefundMode.TRANSFER_FROM_STORE, null, null));
        clearInvocations(outbox);

        refund(order, new RefundRequest(RefundMode.DECLARED_BY_MERCHANT, 5_000L, LocalDate.parse("2026-12-09")));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REFUNDED);
        assertThat(order.getHistory())
                .filteredOn(c -> c.getToStatus() == OrderStatus.REFUNDED)
                .hasSize(1);
        assertThat(savedEvent().getPayload())
                .containsEntry("mode", "DECLARED_BY_MERCHANT")
                .containsEntry("amount", 5_000L);
    }

    @Test
    void aDeclaredRefundIsNotPublishedTwice() {
        Order order = paidOrder();
        var declared = new RefundRequest(RefundMode.DECLARED_BY_MERCHANT, 5_000L, LocalDate.parse("2026-12-09"));
        refund(order, declared);
        clearInvocations(outbox);

        refund(order, declared);
        refund(order, new RefundRequest(RefundMode.TRANSFER_FROM_STORE, null, null));

        verify(outbox, never()).save(any());
    }

    private Order paidOrder() {
        Order order = stored(PaymentMethod.WAVE);
        confirm(payment(order, UUID.randomUUID()), true);
        clearInvocations(outbox);
        return order;
    }

    private Order refund(Order order, RefundRequest request) {
        return ShopContext.run(shopId, () -> orders.refund(order.getId(), request, Actor.MERCHANT));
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
