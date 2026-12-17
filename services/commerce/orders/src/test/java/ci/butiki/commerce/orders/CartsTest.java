package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.catalog.ProductOffers.Offer;
import ci.butiki.commerce.catalog.ProductOffers.VariantOffer;
import ci.butiki.commerce.catalog.ProductOffers;
import ci.butiki.commerce.orders.PricedCart.LineStatus;
import ci.butiki.commerce.payment.PaymentFees;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopCountries;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;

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
    private final Carts carts = new Carts(store, offers, countries);

    @BeforeEach
    void catalog() {
        when(countries.of(shopId)).thenReturn(Country.CI);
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
                        new CartLine(robe, tailleL, 0, null))));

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
        var controller = new PublicCartController(directory, carts, delivery, onlinePayments);
        var settings = DeliverySettings.defaults(shopId);
        settings.apply(new DeliveryOptionsRequest(true, true, null));
        when(delivery.currentSettings()).thenReturn(settings);
        when(onlinePayments.terms(shopId))
                .thenReturn(Optional.of(new OnlinePaymentProperties.Terms(
                        List.of(PaymentMethod.WAVE), "XOF", 250, 150, 100, 2_000_000)));
        when(store.load(shopId, cartId)).thenReturn(List.of());

        assertThat(controller.getCart("chez-awa", cartId, null, false).getBody().lines())
                .isEmpty();
        assertThat(controller.validateCart("chez-awa", cartId, null, false).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(controller.getCart("inconnue", cartId, null, false).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(controller
                        .replaceCart(
                                "chez-awa",
                                cartId,
                                new CartRequest(List.of(new CartLine(attieke, null, 1, null))),
                                null,
                                false)
                        .getBody()
                        .ready())
                .isTrue();
        when(store.load(shopId, cartId)).thenReturn(List.of(new CartLine(attieke, null, 1, null)));
        assertThat(controller.validateCart("chez-awa", cartId, null, false).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        PricedCart delivered =
                controller.getCart("chez-awa", cartId, "Koumassi", false).getBody();
        assertThat(delivered.delivery().feeAmount()).isEqualTo(1_500);
        assertThat(delivered.payableAmount()).isEqualTo(delivered.totalAmount() + 1_500);
        assertThat(delivered.paymentOptions()).isNull();
        long price = delivered.payableAmount();
        long gross = PaymentFees.gross(price, 250, 150);
        assertThat(controller
                        .validateCart("chez-awa", cartId, "Koumassi", false)
                        .getBody()
                        .paymentOptions())
                .containsExactly(
                        new PaymentQuote(PaymentMethod.CASH_ON_DELIVERY, 0, price),
                        new PaymentQuote(PaymentMethod.WAVE, gross - price, gross));
        assertThat(controller.getCart("chez-awa", cartId, " ", false).getBody().delivery())
                .isNull();
        assertThat(controller
                        .invalid(new Carts.InvalidCartException())
                        .getBody()
                        .getProperties())
                .containsEntry("code", "cart.invalid");
    }
}
