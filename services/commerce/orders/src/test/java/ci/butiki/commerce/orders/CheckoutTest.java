package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.StockBusyException;
import ci.butiki.commerce.catalog.StockReservations;
import ci.butiki.commerce.catalog.StockUnavailableException;
import ci.butiki.commerce.orders.DeliveryRejectedException.Reason;
import ci.butiki.commerce.orders.PricedCart.LineStatus;
import ci.butiki.commerce.orders.PricedCart.PricedLine;
import ci.butiki.commerce.payment.OnlineCharge;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import ci.butiki.commerce.tenancy.ShopProfile;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

class CheckoutTest {

    private final UUID shopId = UUID.randomUUID();
    private final UUID cartId = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID key = UUID.randomUUID();

    private final ShopDirectory directory = mock(ShopDirectory.class);
    private final Carts carts = mock(Carts.class);
    private final CartStore cartStore = mock(CartStore.class);
    private final Delivery delivery = mock(Delivery.class);
    private final Orders orders = mock(Orders.class);
    private final OnlinePayments onlinePayments = mock(OnlinePayments.class);
    private final StockReservations stock = mock(StockReservations.class);
    private final OrderRepository repository = mock(OrderRepository.class);
    private final OrderNumbers numbers = mock(OrderNumbers.class);
    private final OrderRateLimiter limiter = mock(OrderRateLimiter.class);
    private final OrderTracking tracking = mock(OrderTracking.class);
    private final PromoPricing promoPricing = mock(PromoPricing.class);
    private final PromoRedemptions redemptions = mock(PromoRedemptions.class);
    private final BlockedPhones blockedPhones = mock(BlockedPhones.class);
    private final Checkout checkout = new Checkout(
            directory,
            carts,
            cartStore,
            delivery,
            onlinePayments,
            orders,
            stock,
            repository,
            numbers,
            limiter,
            tracking,
            promoPricing,
            redemptions,
            blockedPhones,
            mock(PlatformTransactionManager.class));

    private DeliverySettings settings;

    @BeforeEach
    void shopWithCashOnDelivery() {
        when(directory.publishedShopId("chez-awa")).thenReturn(Optional.of(shopId));
        when(directory.holdOpen(shopId)).thenReturn(true);
        when(directory.profileOf(shopId))
                .thenReturn(Optional.of(new ShopProfile("Chez Awa", "chez-awa", Country.CI, "+2250700000001", null)));
        settings = DeliverySettings.defaults(shopId);
        settings.apply(new DeliveryOptionsRequest(true, true, null));
        when(delivery.currentSettings()).thenReturn(settings);
        when(carts.price(eq(shopId), eq(cartId), any())).thenReturn(readyCart(5_000, 2));
        when(delivery.quote(10_000, "Cocody"))
                .thenReturn(
                        new DeliveryQuote(DeliveryQuote.Method.HOME, "Cocody", "Abidjan Nord", 1_500, false, "2 h"));
        when(delivery.quote(10_000, null))
                .thenReturn(new DeliveryQuote(DeliveryQuote.Method.PICKUP, null, null, 0, false, null));
        when(limiter.acquire(any(), any())).thenReturn(Optional.empty());
        when(promoPricing.evaluate(any(), anyLong(), any())).thenReturn(PromoEvaluation.none());
        when(numbers.next(shopId)).thenReturn("1001");
        when(repository.findByIdempotencyKey(key)).thenReturn(Optional.empty());
        when(orders.place(any())).thenAnswer(call -> stored(call.getArgument(0)));
    }

    @Test
    void recomputesTheAmountsAndStoresOnlyWhatTheServerComputed() {
        var placement = checkout.place(request(11_500), key, null);

        assertThat(placement.replayed()).isFalse();
        NewOrder saved = savedOrder();
        assertThat(saved.number()).isEqualTo("1001");
        assertThat(saved.deliveryAmount()).isEqualTo(1_500);
        assertThat(saved.lines()).singleElement().satisfies(line -> {
            assertThat(line.getProductName()).isEqualTo("Pagne wax");
            assertThat(line.getUnitPriceAmount()).isEqualTo(5_000);
            assertThat(line.getQuantity()).isEqualTo(2);
        });
        assertThat(saved.customer().phone()).isEqualTo("+2250712345678");
        assertThat(saved.customer().name()).isEqualTo("Awa K.");
        assertThat(saved.delivery().getZoneName()).isEqualTo("Abidjan Nord");
        assertThat(saved.delivery().getDistrict()).isEqualTo("Riviera 2");
        assertThat(saved.idempotencyKey()).isEqualTo(key);
        assertThat(saved.shop().name()).isEqualTo("Chez Awa");
        assertThat(placement.order().getTotalAmount()).isEqualTo(11_500);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GNF", "GMD"})
    void theOrderIsInTheCurrencyOfTheCart(String code) {
        var cart = readyCart(5_000, 2);
        when(carts.price(eq(shopId), eq(cartId), any()))
                .thenReturn(new PricedCart(cartId, cart.lines(), 10_000, code, 2, true));

        checkout.place(request(11_500), key, null);

        assertThat(savedOrder().currency()).isEqualTo(Currency.getInstance(code));
    }

    @Test
    void aNewOrderGetsItsTrackingTokenAndAReplayDoesNot() {
        when(tracking.issue(eq(shopId), any())).thenReturn("jeton-en-clair");

        var created = checkout.place(request(11_500), key, null);

        assertThat(created.trackingToken()).isEqualTo("jeton-en-clair");
        when(repository.findByIdempotencyKey(key)).thenReturn(Optional.of(created.order()));
        var replay = checkout.place(request(11_500), key, null);
        assertThat(replay.replayed()).isTrue();
        assertThat(replay.trackingToken()).isNull();
    }

    @Test
    void theAccountComesFromTheCallerNeverFromTheBody() {
        UUID account = UUID.randomUUID();

        checkout.place(request(11_500), key, account);
        assertThat(savedOrder().customer().accountId()).isEqualTo(account);
    }

    @Test
    void aShopClosedInTheMeantimeTakesNoOrder() {
        when(directory.holdOpen(shopId)).thenReturn(false);

        assertThatThrownBy(() -> checkout.place(request(11_500), key, null))
                .isInstanceOfSatisfying(
                        OrderRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.SHOP_NOT_FOUND));
        verify(orders, never()).place(any());
    }

    @Test
    void aGuestOrderHasNoAccount() {
        checkout.place(request(11_500), key, null);

        assertThat(savedOrder().customer().accountId()).isNull();
    }

    @Test
    void theChosenPickupPointIsCopiedOnTheOrder() {
        PickupPoint point = pickupPoint();
        when(delivery.pickupPoint(point.getId())).thenReturn(Optional.of(point));

        checkout.place(pickupRequest(point.getId()), key, null);

        NewOrder saved = savedOrder();
        assertThat(saved.delivery().getPickupPointId()).isEqualTo(point.getId());
        assertThat(saved.delivery().getPickupName()).isEqualTo("Marché");
        assertThat(saved.delivery().getPickupAddress()).isEqualTo("Allée 3, Adjamé");
        Order order = stored(saved);
        assertThat(PlacedOrderResponse.of(order, null, null).delivery().pickupName())
                .isEqualTo("Marché");
        assertThat(PlacedOrderResponse.of(order, null, null)
                        .withoutIdentity()
                        .delivery()
                        .pickupAddress())
                .isEqualTo("Allée 3, Adjamé");
        assertThat(TrackingView.of(order, "Chez Awa", "chez-awa")
                        .withSmsStopToken("stop")
                        .pickupName())
                .isEqualTo("Marché");
    }

    @Test
    void thePickupPointIsPartOfTheContentOfTheRequest() {
        assertThat(hashOf(pickupRequest(UUID.randomUUID())))
                .isNotEqualTo(hashOf(pickupRequest(UUID.randomUUID())))
                .isNotEqualTo(hashOf(pickupRequest(null)));
    }

    @ParameterizedTest
    @EnumSource(
            value = Reason.class,
            names = {"PICKUP_POINT_REQUIRED", "PICKUP_POINT_UNAVAILABLE"})
    void anOrderWithoutAUsablePickupPointIsRefused(Reason reason) {
        when(delivery.pickupPoint(any())).thenThrow(new DeliveryRejectedException(reason));

        assertThatThrownBy(() -> checkout.place(pickupRequest(null), key, null))
                .isInstanceOfSatisfying(
                        DeliveryRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(reason));
        verify(orders, never()).place(any());
    }

    private PickupPoint pickupPoint() {
        return new PickupPoint(shopId, 1, new PickupPointRequest("Marché", "Adjamé", "Allée 3", null, null, null));
    }

    private PlaceOrderRequest pickupRequest(UUID pointId) {
        return new PlaceOrderRequest(
                "chez-awa",
                cartId,
                lines(),
                new PlaceOrderRequest.OrderBuyerRequest("Awa K.", "07 12 34 56 78"),
                new PlaceOrderRequest.OrderDeliveryRequest(DeliveryQuote.Method.PICKUP, null, null, null, pointId),
                PaymentMethod.CASH_ON_DELIVERY,
                10_000L,
                false);
    }

    @Test
    void pickupCostsNothingAndKeepsNoAddress() {
        var body = new PlaceOrderRequest(
                "chez-awa",
                cartId,
                lines(),
                new PlaceOrderRequest.OrderBuyerRequest("Awa K.", "07 12 34 56 78"),
                new PlaceOrderRequest.OrderDeliveryRequest(DeliveryQuote.Method.PICKUP, "Cocody", "Riviera", null),
                PaymentMethod.CASH_ON_DELIVERY,
                10_000L,
                false);

        checkout.place(body, key, null);

        NewOrder saved = savedOrder();
        assertThat(saved.deliveryAmount()).isZero();
        assertThat(saved.delivery().getMethod()).isEqualTo(DeliveryQuote.Method.PICKUP);
        assertThat(saved.delivery().getArea()).isNull();
        assertThat(saved.delivery().getDistrict()).isNull();
    }

    @Test
    void cleansTextAndRemembersTheSmsConsent() {
        var body = new PlaceOrderRequest(
                "chez-awa",
                cartId,
                lines(),
                new PlaceOrderRequest.OrderBuyerRequest("  Awa\tK.\n", "0712345678"),
                new PlaceOrderRequest.OrderDeliveryRequest(
                        DeliveryQuote.Method.HOME, " Cocody ", " Riviera\u0000 2 ", "  "),
                PaymentMethod.CASH_ON_DELIVERY,
                11_500L,
                true);

        checkout.place(body, key, null);

        NewOrder saved = savedOrder();
        assertThat(saved.customer().name()).isEqualTo("AwaK.");
        assertThat(saved.delivery().getDistrict()).isEqualTo("Riviera 2");
        assertThat(saved.delivery().getLandmark()).isNull();
        assertThat(saved.smsMarketingConsent()).isTrue();
    }

    @Test
    void reservesTheStockOfEveryLineWithTheOrderAndWithoutExpiryForCashOnDelivery() {
        var placement = checkout.place(request(11_500), key, null);

        verify(stock).reserve(placement.order().getId(), List.of(new StockReservations.Line(productId, null, 2)), null);
    }

    @Test
    void whenAnotherOrderTookTheStockTheCustomerGetsTheCartAsItIsNow() {
        doThrow(new StockUnavailableException(List.of(new StockReservations.Line(productId, null, 2))))
                .when(stock)
                .reserve(any(), any(), any());
        var left = List.of(new PricedLine(
                productId, null, "Pagne wax", null, null, 5_000, 2, 10_000, LineStatus.INSUFFICIENT_STOCK, 1, null));
        when(carts.price(eq(shopId), eq(cartId), any()))
                .thenReturn(readyCart(5_000, 2))
                .thenReturn(new PricedCart(cartId, left, 10_000, "XOF", 2, false));

        assertThatThrownBy(() -> checkout.place(request(11_500), key, null))
                .isInstanceOfSatisfying(OrderRejectedException.class, e -> {
                    assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.CART_CHANGED);
                    assertThat(e.cart().lines().get(0).status()).isEqualTo(LineStatus.INSUFFICIENT_STOCK);
                    assertThat(e.cart().delivery().feeAmount()).isEqualTo(1_500);
                });
        verify(cartStore, never()).save(any(), any(), any());
    }

    @Test
    void aBusyProductIsNotTurnedIntoARejectionOfTheCart() {
        doThrow(new StockBusyException()).when(stock).reserve(any(), any(), any());

        assertThatThrownBy(() -> checkout.place(request(11_500), key, null)).isInstanceOf(StockBusyException.class);
        verify(cartStore, never()).save(any(), any(), any());
    }

    @Test
    void refusesWhenPriceOrStockChanged() {
        var lines = List.of(new PricedLine(
                productId, null, "Pagne wax", null, null, 5_000, 2, 10_000, LineStatus.INSUFFICIENT_STOCK, 1, null));
        when(carts.price(eq(shopId), eq(cartId), any()))
                .thenReturn(new PricedCart(cartId, lines, 10_000, "XOF", 2, false));

        assertThatThrownBy(() -> checkout.place(request(11_500), key, null))
                .isInstanceOfSatisfying(OrderRejectedException.class, e -> {
                    assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.CART_CHANGED);
                    assertThat(e.cart().lines().get(0).status()).isEqualTo(LineStatus.INSUFFICIENT_STOCK);
                    assertThat(e.cart().delivery().feeAmount()).isEqualTo(1_500);
                });
        verify(orders, never()).place(any());
    }

    @Test
    void refusesWhenTheTotalTheCustomerSawIsNotTheCurrentOne() {
        assertThatThrownBy(() -> checkout.place(request(11_000), key, null))
                .isInstanceOfSatisfying(OrderRejectedException.class, e -> {
                    assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.TOTAL_CHANGED);
                    assertThat(e.payableAmount()).isEqualTo(11_500);
                });
        verify(orders, never()).place(any());
    }

    @Test
    void refusesAnAreaTheShopDoesNotServe() {
        when(delivery.quote(10_000, "Cocody")).thenThrow(new DeliveryRejectedException(Reason.UNKNOWN_AREA));

        assertThatThrownBy(() -> checkout.place(request(11_500), key, null))
                .isInstanceOfSatisfying(
                        DeliveryRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.UNKNOWN_AREA));
    }

    @Test
    void refusesCashOnDeliveryWhenTheShopDisabledIt() {
        settings.apply(new DeliveryOptionsRequest(true, false, null));

        assertThatThrownBy(() -> checkout.place(request(11_500), key, null))
                .isInstanceOfSatisfying(
                        OrderRejectedException.class,
                        e -> assertThat(e.reason())
                                .isEqualTo(OrderRejectedException.Reason.PAYMENT_METHOD_UNAVAILABLE));
    }

    @Test
    void onlinePaymentIsNotAvailableYet() {
        for (PaymentMethod method : List.of(PaymentMethod.WAVE, PaymentMethod.CARD)) {
            var body = new PlaceOrderRequest(
                    "chez-awa",
                    cartId,
                    lines(),
                    new PlaceOrderRequest.OrderBuyerRequest("Awa K.", "0712345678"),
                    home(),
                    method,
                    11_500L,
                    false);

            assertThatThrownBy(() -> checkout.place(body, key, null))
                    .isInstanceOfSatisfying(
                            OrderRejectedException.class,
                            e -> assertThat(e.reason())
                                    .isEqualTo(OrderRejectedException.Reason.PAYMENT_METHOD_UNAVAILABLE));
        }
    }

    @Test
    void refusesInvalidFieldsAndSaysWhich() {
        var body = new PlaceOrderRequest(
                "chez-awa",
                cartId,
                lines(),
                new PlaceOrderRequest.OrderBuyerRequest("A", "27 21 23 45 67"),
                new PlaceOrderRequest.OrderDeliveryRequest(DeliveryQuote.Method.HOME, "Cocody", null, null),
                PaymentMethod.CASH_ON_DELIVERY,
                11_500L,
                false);

        assertThatThrownBy(() -> checkout.place(body, key, null))
                .isInstanceOfSatisfying(OrderRejectedException.class, e -> {
                    assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.INVALID);
                    assertThat(e.fields()).containsExactly("customer.name", "customer.phone", "delivery.district");
                });
    }

    @Test
    void anUnknownShopIsNotFound() {
        var body = new PlaceOrderRequest(
                "inconnue",
                cartId,
                lines(),
                new PlaceOrderRequest.OrderBuyerRequest("Awa K.", "0712345678"),
                home(),
                PaymentMethod.CASH_ON_DELIVERY,
                11_500L,
                false);
        when(directory.publishedShopId("inconnue")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> checkout.place(body, key, null))
                .isInstanceOfSatisfying(
                        OrderRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.SHOP_NOT_FOUND));
    }

    @Test
    void theIdempotencyKeyIsRequired() {
        assertThatThrownBy(() -> checkout.place(request(11_500), null, null))
                .isInstanceOfSatisfying(
                        OrderRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.KEY_MISSING));
    }

    @Test
    void sendingTheSameRequestAgainReturnsTheSameOrder() {
        Order first = checkout.place(request(11_500), key, null).order();
        when(repository.findByIdempotencyKey(key)).thenReturn(Optional.of(first));

        var again = checkout.place(request(11_500), key, null);

        assertThat(again.replayed()).isTrue();
        assertThat(again.order()).isSameAs(first);
        verify(orders).place(any());
        verify(limiter).acquire(any(), any());
    }

    @Test
    void theKeyCannotBeReusedWithAnotherContent() {
        Order first = checkout.place(request(11_500), key, null).order();
        when(repository.findByIdempotencyKey(key)).thenReturn(Optional.of(first));
        var other = new PlaceOrderRequest(
                "chez-awa",
                cartId,
                lines(),
                new PlaceOrderRequest.OrderBuyerRequest("Awa K.", "0712345678"),
                new PlaceOrderRequest.OrderDeliveryRequest(DeliveryQuote.Method.HOME, "Cocody", "Angré", null),
                PaymentMethod.CASH_ON_DELIVERY,
                11_500L,
                false);

        assertThatThrownBy(() -> checkout.place(other, key, null))
                .isInstanceOfSatisfying(
                        OrderRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.KEY_REUSED));
    }

    @Test
    void ofTwoSimultaneousSendsTheLoserGetsTheWinnersOrder() {
        Order winner = stored(new NewOrder(
                "1001",
                PaymentMethod.CASH_ON_DELIVERY,
                new Customer(null, "+2250712345678", "Awa K."),
                List.of(new OrderLine(productId, null, "Pagne wax", null, 2, 5_000)),
                1_500,
                Currency.getInstance("XOF"),
                null,
                false,
                key,
                hashOf(request(11_500)),
                null,
                null));
        doThrow(new DataIntegrityViolationException("uq_orders_shop_id_idempotency_key"))
                .when(orders)
                .place(any());
        when(repository.findByIdempotencyKey(key)).thenReturn(Optional.empty(), Optional.empty(), Optional.of(winner));

        var placement = checkout.place(request(11_500), key, null);

        assertThat(placement.replayed()).isTrue();
        assertThat(placement.order()).isSameAs(winner);
        verify(cartStore, never()).save(any(), any(), any());
    }

    @Test
    void theWinnerIsReadBackInANewTransactionOfTheShop() {
        var transactions = new ShopTransactions();
        var checkout = new Checkout(
                directory,
                carts,
                cartStore,
                delivery,
                onlinePayments,
                orders,
                stock,
                repository,
                numbers,
                limiter,
                tracking,
                promoPricing,
                redemptions,
                blockedPhones,
                transactions);
        Order[] committed = new Order[1];
        doAnswer(call -> {
                    // L'autre envoi a validé sa commande pendant que celui-ci attendait l'index unique.
                    committed[0] = stored(call.getArgument(0));
                    throw new DataIntegrityViolationException("uq_orders_shop_id_idempotency_key");
                })
                .when(orders)
                .place(any());
        // Comme la Row-Level Security : sans transaction ouverte pour la boutique, aucune commande n'est visible.
        when(repository.findByIdempotencyKey(key))
                .thenAnswer(
                        call -> transactions.openFor(shopId) ? Optional.ofNullable(committed[0]) : Optional.empty());

        var placement = checkout.place(request(11_500), key, null);

        assertThat(placement.replayed()).isTrue();
        assertThat(placement.order()).isSameAs(committed[0]);
        assertThat(transactions.rolledBack).isEqualTo(1);
        verify(cartStore, never()).save(any(), any(), any());
    }

    @Test
    void aBlockedPhoneIsRefusedWithoutWritingAnything() {
        when(blockedPhones.isBlocked("+2250712345678")).thenReturn(true);

        assertThatThrownBy(() -> checkout.place(request(11_500), key, null))
                .isInstanceOfSatisfying(
                        OrderRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.UNAVAILABLE));

        // L'essai compte dans la limite du numéro, comme pour n'importe quel client.
        verify(limiter).acquire(shopId, "+2250712345678");
        verify(orders, never()).place(any());
        verify(numbers, never()).next(any());
    }

    @Test
    void tooManyOrdersFromTheSamePhone() {
        when(limiter.acquire(shopId, "+2250712345678")).thenReturn(Optional.of(Duration.ofMinutes(20)));

        assertThatThrownBy(() -> checkout.place(request(11_500), key, null))
                .isInstanceOfSatisfying(OrderRejectedException.class, e -> {
                    assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.TOO_MANY);
                    assertThat(e.retryAfter()).isEqualTo(Duration.ofMinutes(20));
                });
        verify(orders, never()).place(any());
    }

    @Test
    void aPromoCodeLowersTheItemsAndIsStoredWithTheOrder() {
        PromoCode code = percentCode(10);
        when(promoPricing.evaluate("PROMO10", 10_000, "XOF")).thenReturn(PromoEvaluation.applied(code, 1_000));
        when(delivery.quote(9_000, "Cocody"))
                .thenReturn(
                        new DeliveryQuote(DeliveryQuote.Method.HOME, "Cocody", "Abidjan Nord", 1_500, false, "2 h"));

        var placement = checkout.place(withPromo(10_500, " promo10 "), key, null);

        NewOrder saved = savedOrder();
        assertThat(saved.discountAmount()).isEqualTo(1_000);
        assertThat(saved.promoCode()).isEqualTo("PROMO10");
        assertThat(saved.deliveryAmount()).isEqualTo(1_500);
        verify(redemptions).redeem(placement.order().getId(), code.getId(), "+2250712345678", 1_000);
    }

    @Test
    void theDeliveryIsQuotedOnTheItemsAfterTheDiscount() {
        PromoCode code = percentCode(10);
        when(promoPricing.evaluate("PROMO10", 10_000, "XOF")).thenReturn(PromoEvaluation.applied(code, 1_000));
        when(delivery.quote(9_000, "Cocody"))
                .thenReturn(new DeliveryQuote(DeliveryQuote.Method.HOME, "Cocody", "Abidjan Nord", 0, true, "2 h"));

        checkout.place(withPromo(9_000, "PROMO10"), key, null);

        assertThat(savedOrder().deliveryAmount()).isZero();
        verify(delivery, never()).quote(10_000, "Cocody");
    }

    @Test
    void thePaymentFeeIsComputedOnThePriceAfterTheDiscount() {
        offerWave(100, 1_000_000);
        PromoCode code = percentCode(10);
        when(promoPricing.evaluate("PROMO10", 10_000, "XOF")).thenReturn(PromoEvaluation.applied(code, 1_000));
        when(delivery.quote(9_000, "Cocody"))
                .thenReturn(
                        new DeliveryQuote(DeliveryQuote.Method.HOME, "Cocody", "Abidjan Nord", 1_500, false, "2 h"));
        long payable = onlinePayments
                .terms(shopId)
                .orElseThrow()
                .charge(10_500)
                .orElseThrow()
                .payableAmount();
        var cash = withPromo(payable, "PROMO10");
        var wave = new PlaceOrderRequest(
                cash.shopSlug(),
                cash.cartId(),
                cash.lines(),
                cash.customer(),
                cash.delivery(),
                PaymentMethod.WAVE,
                payable,
                false,
                "PROMO10");

        checkout.place(wave, key, null);

        assertThat(savedOrder().charge().payableAmount()).isEqualTo(payable);
        assertThat(savedOrder().charge().payableAmount() - savedOrder().charge().feeAmount())
                .isEqualTo(10_500);
    }

    @Test
    void aRefusedCodeGivesTheCartWithoutDiscountAndNoOrder() {
        when(promoPricing.evaluate("PROMO10", 10_000, "XOF"))
                .thenReturn(PromoEvaluation.rejected(new PromoProblem(PromoProblem.Reason.MIN_NOT_REACHED, 20_000L)));

        assertThatThrownBy(() -> checkout.place(withPromo(11_500, "PROMO10"), key, null))
                .isInstanceOfSatisfying(OrderRejectedException.class, e -> {
                    assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.PROMO_REJECTED);
                    assertThat(e.promoProblem().reason()).isEqualTo(PromoProblem.Reason.MIN_NOT_REACHED);
                    assertThat(e.promoProblem().minOrderAmount()).isEqualTo(20_000);
                    assertThat(e.cart().discountAmount()).isZero();
                    assertThat(e.cart().discount()).isNull();
                    assertThat(e.cart().payableAmount()).isEqualTo(11_500);
                });
        verify(orders, never()).place(any());
    }

    @Test
    void aCodeTakenByAnotherOrderMeanwhileCancelsTheWholeOrder() {
        PromoCode code = percentCode(10);
        when(promoPricing.evaluate("PROMO10", 10_000, "XOF")).thenReturn(PromoEvaluation.applied(code, 1_000));
        when(delivery.quote(9_000, "Cocody"))
                .thenReturn(
                        new DeliveryQuote(DeliveryQuote.Method.HOME, "Cocody", "Abidjan Nord", 1_500, false, "2 h"));
        doThrow(new PromoRejectedException(PromoProblem.of(PromoProblem.Reason.EXHAUSTED)))
                .when(redemptions)
                .redeem(any(), any(), any(), anyLong());

        assertThatThrownBy(() -> checkout.place(withPromo(10_500, "PROMO10"), key, null))
                .isInstanceOfSatisfying(OrderRejectedException.class, e -> {
                    assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.PROMO_REJECTED);
                    assertThat(e.promoProblem().reason()).isEqualTo(PromoProblem.Reason.EXHAUSTED);
                    assertThat(e.cart().payableAmount()).isEqualTo(11_500);
                });
        verify(cartStore, never()).save(any(), any(), any());
    }

    @Test
    void anOrderWithoutCodeKeepsTheFingerprintItHadBeforePromoCodes() throws Exception {
        PlaceOrderRequest body = request(11_500);
        // Empreinte d'avant les codes promo : les mêmes éléments, dans le même ordre, séparés par un caractère nul.
        var canonical = new StringBuilder();
        for (Object part : List.of(
                "chez-awa",
                cartId,
                productId,
                "null",
                2,
                5_000L,
                "Awa K.",
                "+2250712345678",
                "HOME",
                "Cocody",
                "Riviera 2",
                "portail bleu",
                "CASH_ON_DELIVERY",
                11_500L,
                false)) {
            canonical.append(part).append('\u0000');
        }
        String expected = java.util.HexFormat.of()
                .formatHex(java.security.MessageDigest.getInstance("SHA-256")
                        .digest(canonical.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));

        assertThat(hashOf(body)).isEqualTo(expected);
        assertThat(hashOf(withPromo(11_500, "PROMO10"))).isNotEqualTo(expected);
        assertThat(hashOf(withPromo(11_500, " promo10 "))).isEqualTo(hashOf(withPromo(11_500, "PROMO10")));
    }

    @Test
    void emptiesTheCartOnlyAfterANewOrder() {
        checkout.place(request(11_500), key, null);

        verify(cartStore, timeout(1_000)).save(shopId, cartId, List.of());
    }

    @Test
    void aCartThatCannotBeEmptiedDoesNotFailTheOrder() {
        doThrow(new IllegalStateException("Valkey injoignable")).when(cartStore).save(any(), any(), any());

        assertThat(checkout.place(request(11_500), key, null).order().getNumber())
                .isEqualTo("1001");
    }

    @Test
    void anOnlineOrderIsChargedTheFeesReservesTheStockAndAsksForThePayment() {
        offerWave(100, 2_000_000);
        Instant expiresAt = Instant.parse("2026-12-11T10:15:00Z");
        when(stock.onlinePaymentHold()).thenReturn(Duration.ofMinutes(15));
        when(stock.reserve(any(), any(), eq(Duration.ofMinutes(15)))).thenReturn(expiresAt);

        var placement = checkout.place(waveRequest(11_973), key, null);

        assertThat(savedOrder().charge()).isEqualTo(new OnlineCharge(473, 11_973, 250, 150));
        verify(orders).awaitPayment(eq(placement.order()), eq(expiresAt), any());
    }

    @Test
    void anOnlineOrderIsRefusedWhenTheCustomerSawAnotherAmount() {
        offerWave(100, 2_000_000);

        assertThatThrownBy(() -> checkout.place(waveRequest(11_500), key, null))
                .isInstanceOfSatisfying(OrderRejectedException.class, e -> {
                    assertThat(e.reason()).isEqualTo(OrderRejectedException.Reason.TOTAL_CHANGED);
                    assertThat(e.payableAmount()).isEqualTo(11_973);
                });
        verify(orders, never()).place(any());
    }

    @Test
    void onlinePaymentIsRefusedWhenNotOfferedOrOutOfRange() {
        assertThatThrownBy(() -> checkout.place(waveRequest(11_973), key, null))
                .isInstanceOfSatisfying(
                        OrderRejectedException.class,
                        e -> assertThat(e.reason())
                                .isEqualTo(OrderRejectedException.Reason.PAYMENT_METHOD_UNAVAILABLE));
        offerWave(100, 11_000);
        assertThatThrownBy(() -> checkout.place(waveRequest(11_973), key, null))
                .isInstanceOfSatisfying(
                        OrderRejectedException.class,
                        e -> assertThat(e.reason())
                                .isEqualTo(OrderRejectedException.Reason.PAYMENT_METHOD_UNAVAILABLE));
        verify(orders, never()).place(any());
    }

    private void offerWave(long min, long max) {
        when(onlinePayments.terms(shopId))
                .thenReturn(Optional.of(
                        new OnlinePaymentProperties.Terms(List.of(PaymentMethod.WAVE), "XOF", 250, 150, min, max)));
    }

    private PlaceOrderRequest waveRequest(long expected) {
        var cash = request(expected);
        return new PlaceOrderRequest(
                cash.shopSlug(),
                cash.cartId(),
                cash.lines(),
                cash.customer(),
                cash.delivery(),
                PaymentMethod.WAVE,
                expected,
                cash.smsMarketingConsent());
    }

    private NewOrder savedOrder() {
        ArgumentCaptor<NewOrder> captor = ArgumentCaptor.forClass(NewOrder.class);
        verify(orders).place(captor.capture());
        return captor.getValue();
    }

    private Order stored(NewOrder request) {
        return new Order(
                shopId,
                request.number(),
                request.paymentMethod(),
                request.customer(),
                request.lines(),
                request.deliveryAmount(),
                request.currency(),
                request.delivery(),
                request.smsMarketingConsent(),
                request.idempotencyKey(),
                request.requestHash(),
                Instant.parse("2026-12-11T10:00:00Z"));
    }

    private PlaceOrderRequest withPromo(long expected, String promoCode) {
        var base = request(expected);
        return new PlaceOrderRequest(
                base.shopSlug(),
                base.cartId(),
                base.lines(),
                base.customer(),
                base.delivery(),
                base.paymentMethod(),
                expected,
                false,
                promoCode);
    }

    private PromoCode percentCode(int percent) {
        return new PromoCode(
                shopId,
                "XOF",
                new PromoCode.Terms(
                        "PROMO10", PromoKind.PERCENT, percent, null, null, 0, Instant.EPOCH, null, null, null),
                true);
    }

    private String hashOf(PlaceOrderRequest body) {
        return Checkout.Input.read(body).hash();
    }

    private PricedCart readyCart(long unitPrice, int quantity) {
        var line = new PricedLine(
                productId,
                null,
                "Pagne wax",
                null,
                null,
                unitPrice,
                quantity,
                unitPrice * quantity,
                LineStatus.OK,
                null,
                null);
        return new PricedCart(cartId, List.of(line), unitPrice * quantity, "XOF", quantity, true);
    }

    private List<PlaceOrderRequest.OrderItemRequest> lines() {
        return List.of(new PlaceOrderRequest.OrderItemRequest(productId, null, 2, 5_000L));
    }

    private PlaceOrderRequest.OrderDeliveryRequest home() {
        return new PlaceOrderRequest.OrderDeliveryRequest(
                DeliveryQuote.Method.HOME, "Cocody", "Riviera 2", "portail bleu");
    }

    private PlaceOrderRequest request(long expected) {
        return new PlaceOrderRequest(
                "chez-awa",
                cartId,
                lines(),
                new PlaceOrderRequest.OrderBuyerRequest("Awa K.", "07 12 34 56 78"),
                home(),
                PaymentMethod.CASH_ON_DELIVERY,
                expected,
                false);
    }

    /** Transactions factices : retient si une transaction est ouverte, et pour quelle boutique. */
    private static final class ShopTransactions implements PlatformTransactionManager {

        private UUID openShop;
        private int rolledBack;

        boolean openFor(UUID shopId) {
            return shopId.equals(openShop);
        }

        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            openShop = ShopContext.current().orElse(null);
            return new SimpleTransactionStatus();
        }

        @Override
        public void commit(TransactionStatus status) {
            openShop = null;
        }

        @Override
        public void rollback(TransactionStatus status) {
            openShop = null;
            rolledBack++;
        }
    }
}
