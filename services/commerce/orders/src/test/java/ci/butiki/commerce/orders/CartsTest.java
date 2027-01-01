package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.ProductOffers;
import ci.butiki.commerce.catalog.ProductOffers.Offer;
import ci.butiki.commerce.catalog.ProductOffers.VariantOffer;
import ci.butiki.commerce.orders.PricedCart.LineStatus;
import ci.butiki.commerce.payment.PaymentFees;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopCountries;
import ci.butiki.commerce.tenancy.ShopDirectory;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

class CartsTest {

    private final UUID shopId = UUID.randomUUID();
    private final UUID cartId = UUID.randomUUID();
    private final UUID robe = UUID.randomUUID();
    private final UUID tailleM = UUID.randomUUID();
    private final UUID tailleL = UUID.randomUUID();
    private final UUID attieke = UUID.randomUUID();
    private final CartStore store = mock(CartStore.class);
    private final ProductOffers offers = mock(ProductOffers.class);
    private final ShopCountries countries = mock(ShopCountries.class);
    private final CartCreationLimiter creations = mock(CartCreationLimiter.class);
    private final Carts carts = new Carts(store, offers, countries, creations);

    @BeforeEach
    void catalog() {
        when(countries.of(shopId)).thenReturn(Country.CI);
        when(offers.existing(anyCollection())).thenReturn(Set.of(robe, attieke));
        when(offers.offers(anyCollection()))
                .thenReturn(Map.of(
                        robe,
                        new Offer(
                                robe,
                                "Robe en wax",
                                "https://img/robe.webp",
                                15_000,
                                "XOF",
                                3,
                                List.of(
                                        new VariantOffer(tailleM, "M", 15_000, 3),
                                        new VariantOffer(tailleL, "L", 17_000, 0))),
                        attieke,
                        new Offer(attieke, "Attiéké", null, 1_000, "XOF", 10, List.of())));
    }

    @Test
    void pricesEachLineWithTheCurrentPriceAndMergesDuplicates() {
        var cart = carts.replace(
                shopId,
                cartId,
                new CartRequest(List.of(
                        new CartLine(robe, tailleM, 1, 15_000L),
                        new CartLine(attieke, null, 2, null),
                        new CartLine(attieke, null, 3, 1_000L),
                        new CartLine(robe, tailleL, 0, null))),
                "203.0.113.9");

        assertThat(cart.lines()).hasSize(2);
        assertThat(cart.lines().get(0).variantLabel()).isEqualTo("M");
        assertThat(cart.lines().get(1).quantity()).isEqualTo(5);
        assertThat(cart.totalAmount()).isEqualTo(15_000 + 5 * 1_000);
        assertThat(cart.itemCount()).isEqualTo(6);
        assertThat(cart.ready()).isTrue();
        verify(store).save(eq(shopId), eq(cartId), any());
    }

    @Test
    void flagsPriceChangesMissingStockAndProductsNoLongerOnSale() {
        when(store.load(shopId, cartId))
                .thenReturn(List.of(
                        new CartLine(robe, tailleM, 4, 15_000L),
                        new CartLine(robe, tailleL, 1, null),
                        new CartLine(attieke, null, 1, 900L),
                        new CartLine(robe, null, 1, null),
                        new CartLine(UUID.randomUUID(), null, 1, null)));

        var cart = carts.get(shopId, cartId);

        assertThat(cart.lines())
                .extracting(PricedCart.PricedLine::status)
                .containsExactly(
                        LineStatus.INSUFFICIENT_STOCK,
                        LineStatus.INSUFFICIENT_STOCK,
                        LineStatus.PRICE_CHANGED,
                        LineStatus.UNAVAILABLE,
                        LineStatus.UNAVAILABLE);
        assertThat(cart.lines().get(0).available()).isEqualTo(3);
        assertThat(cart.lines().get(1).available()).isZero();
        assertThat(cart.lines().get(2).previousPriceAmount()).isEqualTo(900L);
        assertThat(cart.ready()).isFalse();
    }

    @Test
    void neverKeepsAProductTheShopDoesNotHave() {
        var unknown = new CartLine(UUID.randomUUID(), null, 1, null);
        var known = new CartLine(attieke, null, 1, null);

        var cart = carts.replace(shopId, cartId, new CartRequest(List.of(known, unknown)), "203.0.113.9");

        assertThat(cart.lines())
                .extracting(PricedCart.PricedLine::status)
                .containsExactly(LineStatus.OK, LineStatus.UNAVAILABLE);
        verify(store).save(shopId, cartId, List.of(known));

        UUID other = UUID.randomUUID();
        carts.replace(shopId, other, new CartRequest(List.of(unknown)), "203.0.113.9");
        verify(store).save(shopId, other, List.of());
        verify(creations).acquire("203.0.113.9");
    }

    @Test
    void refusesNewCartsOverTheLimitButStillSavesExistingOnes() {
        var request = new CartRequest(List.of(new CartLine(attieke, null, 1, null)));
        when(creations.acquire("203.0.113.9")).thenReturn(Optional.of(Duration.ofSeconds(42)));

        assertThatThrownBy(() -> carts.replace(shopId, cartId, request, "203.0.113.9"))
                .isInstanceOfSatisfying(ErrorResponseException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(e.getHeaders().getFirst("Retry-After")).isEqualTo("42");
                    assertThat(e.getBody().getProperties()).containsEntry("code", "cart.too-many");
                });
        verify(store, never()).save(any(), any(), any());

        when(store.exists(shopId, cartId)).thenReturn(true);
        carts.replace(shopId, cartId, request, "203.0.113.9");
        verify(store).save(shopId, cartId, request.lines());
    }

    @ParameterizedTest
    @EnumSource(
            value = Country.class,
            names = {"CI", "GN", "GM"})
    void theCartIsInTheCurrencyOfTheShopEvenWhenEmpty(Country country) {
        when(countries.of(shopId)).thenReturn(country);
        when(store.load(shopId, cartId)).thenReturn(List.of());

        assertThat(carts.get(shopId, cartId).currency())
                .isEqualTo(country.currency().getCurrencyCode());
    }

    @Test
    void capsQuantitiesAndRefusesTooManyLines() {
        assertThat(Carts.normalize(List.of(new CartLine(attieke, null, 500, null)))
                        .getFirst()
                        .quantity())
                .isEqualTo(Carts.MAX_QUANTITY);
        var many = IntStream.range(0, Carts.MAX_LINES + 1)
                .mapToObj(i -> new CartLine(UUID.randomUUID(), null, 1, null))
                .toList();
        assertThatThrownBy(() -> Carts.normalize(many)).isInstanceOf(Carts.InvalidCartException.class);
    }

    @Test
    void publicRoutesOnlyServePublishedShopsAndValidateRefusesAnEmptyOrStaleCart() {
        var directory = new ShopDirectory() {
            @Override
            public Optional<UUID> publishedShopId(String slug) {
                return "chez-awa".equals(slug) ? Optional.of(shopId) : Optional.empty();
            }

            @Override
            public Optional<String> slugOf(UUID id) {
                return Optional.empty();
            }
        };
        Delivery delivery = mock(Delivery.class);
        when(delivery.quote(anyLong(), eq("Koumassi")))
                .thenReturn(new DeliveryQuote(DeliveryQuote.Method.HOME, "Koumassi", "Sud", 1_500, false, "24 h"));
        OnlinePayments onlinePayments = mock(OnlinePayments.class);
        PromoPricing promoPricing = mock(PromoPricing.class);
        when(promoPricing.evaluate(any(), anyLong(), any())).thenReturn(PromoEvaluation.none());
        HttpServletRequest request = mock(HttpServletRequest.class);
        var controller = new PublicCartController(
                directory, carts, delivery, onlinePayments, promoPricing, mock(PromoRateLimiter.class));
        var settings = DeliverySettings.defaults(shopId);
        settings.apply(new DeliveryOptionsRequest(true, true, null));
        when(delivery.currentSettings()).thenReturn(settings);
        when(onlinePayments.terms(shopId))
                .thenReturn(Optional.of(new OnlinePaymentProperties.Terms(
                        List.of(PaymentMethod.WAVE), "XOF", 250, 150, 100, 2_000_000)));
        when(store.load(shopId, cartId)).thenReturn(List.of());

        assertThat(controller
                        .getCart("chez-awa", cartId, null, false, null, request)
                        .getBody()
                        .lines())
                .isEmpty();
        assertThat(controller
                        .validateCart("chez-awa", cartId, null, false, null, null, request)
                        .getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(controller
                        .getCart("inconnue", cartId, null, false, null, request)
                        .getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(controller
                        .replaceCart(
                                "chez-awa",
                                cartId,
                                new CartRequest(List.of(new CartLine(attieke, null, 1, null))),
                                null,
                                false,
                                request)
                        .getBody()
                        .ready())
                .isTrue();
        when(store.load(shopId, cartId)).thenReturn(List.of(new CartLine(attieke, null, 1, null)));
        assertThat(controller
                        .validateCart("chez-awa", cartId, null, false, null, null, request)
                        .getStatusCode())
                .isEqualTo(HttpStatus.OK);
        PricedCart delivered = controller
                .getCart("chez-awa", cartId, "Koumassi", false, null, request)
                .getBody();
        assertThat(delivered.delivery().feeAmount()).isEqualTo(1_500);
        assertThat(delivered.payableAmount()).isEqualTo(delivered.totalAmount() + 1_500);
        assertThat(delivered.paymentOptions()).isNull();
        long price = delivered.payableAmount();
        long gross = PaymentFees.gross(price, 250, 150);
        assertThat(controller
                        .validateCart("chez-awa", cartId, "Koumassi", false, null, null, request)
                        .getBody()
                        .paymentOptions())
                .containsExactly(
                        new PaymentQuote(PaymentMethod.CASH_ON_DELIVERY, 0, price),
                        new PaymentQuote(PaymentMethod.WAVE, gross - price, gross));
        assertThat(controller
                        .getCart("chez-awa", cartId, " ", false, null, request)
                        .getBody()
                        .delivery())
                .isNull();
        assertThat(controller
                        .invalid(new Carts.InvalidCartException())
                        .getBody()
                        .getProperties())
                .containsEntry("code", "cart.invalid");
    }

    @Test
    void aPromoCodeLowersTheItemsAndTheDeliveryIsQuotedOnWhatIsLeft() {
        var directory = directoryOfTheShop();
        Delivery delivery = mock(Delivery.class);
        PromoPricing promoPricing = mock(PromoPricing.class);
        PromoRateLimiter limiter = mock(PromoRateLimiter.class);
        var controller =
                new PublicCartController(directory, carts, delivery, mock(OnlinePayments.class), promoPricing, limiter);
        when(store.load(shopId, cartId)).thenReturn(List.of(new CartLine(attieke, null, 2, null)));
        long subtotal = carts.get(shopId, cartId).totalAmount();
        PromoCode code = new PromoCode(
                shopId,
                "XOF",
                new PromoCode.Terms(
                        "DIX", PromoKind.PERCENT, 10, null, null, 0, java.time.Instant.EPOCH, null, null, null),
                true);
        when(promoPricing.evaluate("dix", subtotal, "XOF")).thenReturn(PromoEvaluation.applied(code, 1_000));
        when(limiter.acquire(any(), any(), any())).thenReturn(Optional.empty());
        when(delivery.quote(subtotal - 1_000, "Koumassi"))
                .thenReturn(new DeliveryQuote(DeliveryQuote.Method.HOME, "Koumassi", "Sud", 0, true, "24 h"));

        PricedCart cart = controller
                .getCart("chez-awa", cartId, "Koumassi", false, "dix", mock(HttpServletRequest.class))
                .getBody();

        assertThat(cart.totalAmount()).isEqualTo(subtotal);
        assertThat(cart.discountAmount()).isEqualTo(1_000);
        assertThat(cart.discount().code()).isEqualTo("DIX");
        assertThat(cart.delivery().free()).isTrue();
        assertThat(cart.payableAmount()).isEqualTo(subtotal - 1_000);
        assertThat(cart.promoProblem()).isNull();
    }

    @Test
    void aRefusedCodeKeepsTheCartAndSaysWhy() {
        var directory = directoryOfTheShop();
        PromoPricing promoPricing = mock(PromoPricing.class);
        PromoRateLimiter limiter = mock(PromoRateLimiter.class);
        var controller = new PublicCartController(
                directory, carts, mock(Delivery.class), mock(OnlinePayments.class), promoPricing, limiter);
        when(store.load(shopId, cartId)).thenReturn(List.of(new CartLine(attieke, null, 2, null)));
        long subtotal = carts.get(shopId, cartId).totalAmount();
        var problem = new PromoProblem(PromoProblem.Reason.MIN_NOT_REACHED, 50_000L);
        when(promoPricing.evaluate("GROS", subtotal, "XOF")).thenReturn(PromoEvaluation.rejected(problem));
        when(limiter.acquire(any(), any(), any())).thenReturn(Optional.empty());

        var response = controller.getCart("chez-awa", cartId, null, false, "GROS", mock(HttpServletRequest.class));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().promoProblem()).isEqualTo(problem);
        assertThat(response.getBody().discount()).isNull();
        assertThat(response.getBody().payableAmount()).isEqualTo(subtotal);
    }

    @Test
    void tooManyDifferentCodesAreRefusedWithRetryAfter() {
        var directory = directoryOfTheShop();
        PromoRateLimiter limiter = mock(PromoRateLimiter.class);
        var controller = new PublicCartController(
                directory, carts, mock(Delivery.class), mock(OnlinePayments.class), mock(PromoPricing.class), limiter);
        when(store.load(shopId, cartId)).thenReturn(List.of(new CartLine(attieke, null, 1, null)));
        when(limiter.acquire("chez-awa", "203.0.113.9", "ESSAI-11"))
                .thenReturn(Optional.of(java.time.Duration.ofSeconds(42)));
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("X-Client-Ip")).thenReturn("203.0.113.9");

        assertThatThrownBy(() -> controller.getCart("chez-awa", cartId, null, false, "essai-11", request))
                .isInstanceOfSatisfying(org.springframework.web.ErrorResponseException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(e.getHeaders().getFirst("Retry-After")).isEqualTo("42");
                    assertThat(e.getBody().getProperties()).containsEntry("code", "promo.too-many");
                });
    }

    private ShopDirectory directoryOfTheShop() {
        return new ShopDirectory() {
            @Override
            public Optional<UUID> publishedShopId(String slug) {
                return "chez-awa".equals(slug) ? Optional.of(shopId) : Optional.empty();
            }

            @Override
            public Optional<String> slugOf(UUID id) {
                return Optional.empty();
            }
        };
    }
}
