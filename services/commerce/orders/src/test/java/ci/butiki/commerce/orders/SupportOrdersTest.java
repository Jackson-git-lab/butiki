package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.orders.SupportOrderViews.SupportOrderSearch;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Currency;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

class SupportOrdersTest {

    private static final Instant NOW = Instant.parse("2026-12-31T10:00:00Z");
    private static final String PHONE = "+2250712345678";

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final OrderRepository repository = mock(OrderRepository.class);
    private final ShopDirectory shops = mock(ShopDirectory.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final ClientIpFingerprint fingerprint = new ClientIpFingerprint("cle-de-test-suffisante");
    private final SupportOrders support = new SupportOrders(
            jdbc, repository, shops, fingerprint, Clock.fixed(NOW, ZoneOffset.UTC), transactionManager);

    private final UUID shopId = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();

    SupportOrdersTest() {
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aSearchReadsAllShopsMasksThePhoneAndIsLoggedWithoutIt() throws Exception {
        ResultSet row = mock(ResultSet.class);
        when(row.getObject("shop_id", UUID.class)).thenReturn(shopId);
        when(row.getObject("id", UUID.class)).thenReturn(UUID.randomUUID());
        when(row.getString("number")).thenReturn("1001");
        when(row.getString("status")).thenReturn("PAID");
        when(row.getString("payment_method")).thenReturn("WAVE");
        when(row.getTimestamp("created_at")).thenReturn(Timestamp.from(NOW));
        when(row.getString("currency")).thenReturn("XOF");
        when(row.getString("customer_phone")).thenReturn(PHONE);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(call -> List.of(((RowMapper<Object>) call.getArgument(1)).mapRow(row, 0)));
        when(shops.nameOf(shopId)).thenReturn(Optional.of("Chez Awa"));

        var found = support.search(new SupportOrderSearch(null, " ", "07 12 34 56 78"), actor);

        assertThat(found.items()).singleElement().satisfies(o -> {
            assertThat(o.shopName()).isEqualTo("Chez Awa");
            assertThat(o.maskedPhone()).isEqualTo("+225 •••• 78");
        });
        verify(jdbc).queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), args.capture());
        assertThat(sql.getValue()).contains("limit 50").contains("customer_phone = ?");
        assertThat(args.getValue()).containsExactly(Timestamp.from(NOW.minus(90, ChronoUnit.DAYS)), PHONE);
        ArgumentCaptor<Object[]> logged = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(contains("support_access_log"), logged.capture());
        assertThat(logged.getValue()).contains(actor, "SEARCH").doesNotContain(PHONE);
    }

    @Test
    void aShopSearchFiltersByShopAndNumber() {
        support.search(new SupportOrderSearch(shopId, "1001", null), actor);
        support.search(new SupportOrderSearch(shopId, null, null), actor);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, org.mockito.Mockito.times(2)).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        assertThat(sql.getAllValues().get(0)).contains("shop_id = ?").contains("number = ?");
        assertThat(sql.getAllValues().get(1)).contains("shop_id = ?").doesNotContain("number = ?");
    }

    @ParameterizedTest
    @CsvSource(
            nullValues = "-",
            value = {
                "-, -, -",
                "-, 1001, -",
                "-, -, 0712",
                "-, -, 12345678",
                "-, -, +99900000000",
                "00000000-0000-0000-0000-000000000001, 10a, -",
                "00000000-0000-0000-0000-000000000001, 1001, +2250712345678"
            })
    void partialOrAmbiguousCriteriaAreRefused(UUID shop, String number, String phone) {
        assertThatThrownBy(() -> support.search(new SupportOrderSearch(shop, number, phone), actor))
                .isInstanceOf(InvalidSupportSearchException.class);
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void readingAnOrderMasksThePhoneLeavesOutTheLandmarkAndIsLogged() {
        var order = new Order(
                shopId,
                "1001",
                PaymentMethod.CASH_ON_DELIVERY,
                new Customer(null, PHONE, "Awa Koné"),
                List.of(new OrderLine(UUID.randomUUID(), null, "Pagne", null, 2, 500)),
                100,
                Currency.getInstance("XOF"),
                DeliveryAddress.home("Cocody", "Riviera", "Près de la pharmacie", "Abidjan", "24 h"),
                false,
                null,
                null,
                NOW);
        when(repository.findById(new OrderKey(shopId, order.getId()))).thenAnswer(call -> {
            assertThat(ShopContext.current()).contains(shopId);
            return Optional.of(order);
        });

        // La date de création est posée par la base : absente ici.
        var detail = support.read(shopId, order.getId(), actor);

        assertThat(detail.summary().maskedPhone()).isEqualTo("+225 •••• 78");
        assertThat(detail.deliveryArea()).isEqualTo("Cocody");
        assertThat(detail.toString()).doesNotContain(PHONE, "Riviera", "pharmacie");
        assertThat(detail.lines()).hasSize(1);
        assertThat(detail.history()).hasSize(1);
        ArgumentCaptor<Object[]> logged = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(contains("support_access_log"), logged.capture());
        assertThat(logged.getValue()).contains(actor, "VIEW", shopId, order.getId());
    }

    @Test
    void anUnknownOrderIsNotFoundAndNotLogged() {
        assertThatThrownBy(() -> support.read(shopId, UUID.randomUUID(), actor))
                .isInstanceOf(NoSuchElementException.class);
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void anErasedCustomerHasNoPhone() {
        assertThat(SupportOrders.mask(ErasedCustomer.PHONE)).isNull();
        assertThat(SupportOrders.mask(null)).isNull();
        assertThat(SupportOrders.mask("abc")).isNull();
    }
}
