package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.time.Instant;
import java.util.Base64;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class OrderTrackingTest {

    private final UUID shopId = UUID.randomUUID();
    private final Orders orders = mock(Orders.class);
    private final ShopDirectory directory = mock(ShopDirectory.class);
    private final EntityManager entities = mock(EntityManager.class);
    private final Query query = mock(Query.class, RETURNS_SELF);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final OrderTracking tracking =
            new OrderTracking(orders, directory, mock(SmsUnsubscribe.class), transactions, "cle-de-test");

    OrderTrackingTest() {
        ReflectionTestUtils.setField(tracking, "entities", entities);
        when(entities.createNativeQuery(anyString())).thenReturn(query);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    }

    @Test
    void aTokenIs256BitsOfBase64urlAndNeverRepeats() {
        var seen = new HashSet<String>();
        for (int i = 0; i < 200; i++) {
            String token = OrderTracking.newToken();
            assertThat(token).matches("[A-Za-z0-9_-]{43}");
            assertThat(Base64.getUrlDecoder().decode(token)).hasSize(32);
            assertThat(OrderTracking.wellFormed(token)).isTrue();
            seen.add(token);
        }
        assertThat(seen).hasSize(200);
    }

    @Test
    void theHashIsTheKnownSha256InHexadecimal() {
        assertThat(OrderTracking.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "court",
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA.AA",
                "' OR 1=1 --"
            })
    void aMalformedTokenIsRefusedWithoutTouchingTheDatabase(String token) {
        assertThat(OrderTracking.wellFormed(token)).isFalse();
        assertThat(tracking.find(token)).isEmpty();
        org.mockito.Mockito.verifyNoInteractions(entities);
    }

    @Test
    void issueStoresOnlyTheHashOfTheTokenItReturns() {
        String token = tracking.issue(shopId, UUID.randomUUID());

        assertThat(OrderTracking.wellFormed(token)).isTrue();
        verify(query).setParameter("hash", OrderTracking.hash(token));
        verify(query).executeUpdate();
    }

    /** Même exemple que dans Notifications : les deux services doivent calculer le même code. */
    @Test
    void theShortCodeIsDerivedFromTheOrderWithTheSharedKey() {
        var codes = new TrackingCodes("cle-de-test");
        UUID shop = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID order = UUID.fromString("00000000-0000-0000-0000-000000000002");

        assertThat(codes.code(shop, order)).isEqualTo("2y2UrlunwBAe");
        assertThat(new TrackingCodes("autre-cle").code(shop, order)).isNotEqualTo("2y2UrlunwBAe");
        assertThat(codes.code(shop, UUID.randomUUID())).matches("[A-Za-z0-9]{12}");
    }

    @Test
    void issueAlsoStoresTheHashOfTheShortCode() {
        UUID orderId = UUID.randomUUID();

        tracking.issue(shopId, orderId);

        verify(query)
                .setParameter("codeHash", OrderTracking.hash(new TrackingCodes("cle-de-test").code(shopId, orderId)));
    }

    @Test
    void aShortCodeIsLookedUpByItsHash() {
        when(query.getResultList()).thenReturn(List.of());

        assertThat(tracking.find("2y2UrlunwBAe")).isEmpty();

        verify(query).setParameter("hash", OrderTracking.hash("2y2UrlunwBAe"));
    }

    @Test
    void anUnknownTokenFindsNothing() {
        when(query.getResultList()).thenReturn(List.of());

        assertThat(tracking.find(OrderTracking.newToken())).isEmpty();
    }

    @Test
    void aKnownTokenIsReadUnderTheShopOfTheOrder() {
        UUID orderId = UUID.randomUUID();
        String token = OrderTracking.newToken();
        when(query.getResultList()).thenReturn(List.of((Object) new Object[] {shopId, orderId}));
        when(directory.nameOf(shopId)).thenReturn(Optional.of("Chez Awa"));
        when(directory.slugOf(shopId)).thenReturn(Optional.of("chez-awa"));
        when(orders.get(orderId)).thenAnswer(call -> {
            assertThat(ShopContext.current()).contains(shopId);
            return order();
        });

        Optional<TrackingView> view = tracking.find(token);

        verify(query).setParameter("hash", OrderTracking.hash(token));
        assertThat(view).hasValueSatisfying(found -> {
            assertThat(found.number()).isEqualTo("1001");
            assertThat(found.shopName()).isEqualTo("Chez Awa");
            assertThat(found.shopSlug()).isEqualTo("chez-awa");
        });
        verify(orders).get(eq(orderId));
    }

    static Order order() {
        var lines = List.of(
                new OrderLine(UUID.randomUUID(), null, "Pagne wax", "Rouge", 2, 5_000),
                new OrderLine(UUID.randomUUID(), null, "Foulard", null, 1, 3_000));
        return new Order(
                UUID.randomUUID(),
                "1001",
                PaymentMethod.CASH_ON_DELIVERY,
                new Customer(null, "+2250712345678", "Awa Koné"),
                lines,
                1_500,
                Currency.getInstance("XOF"),
                DeliveryAddress.home("Cocody", "Riviera 2", "Derrière la pharmacie", "Abidjan nord", "2 h"),
                false,
                null,
                null,
                Instant.parse("2026-12-10T10:00:00Z"));
    }
}
