package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.orders.CustomerRejectedException.Reason;
import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

class MerchantCustomersTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");

    private final ShopCustomerRepository customers = mock(ShopCustomerRepository.class);
    private final CustomerAddressRepository addresses = mock(CustomerAddressRepository.class);
    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderEventRepository outbox = mock(OrderEventRepository.class);
    private final BlockedPhones blockedPhones = mock(BlockedPhones.class);
    private final MerchantCustomers merchant = new MerchantCustomers(
            customers, addresses, orders, outbox, blockedPhones, Clock.fixed(NOW, ZoneOffset.UTC));
    private final UUID shopId = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();

    private ShopCustomer stored(String phone, String email) {
        ShopCustomer customer = new ShopCustomer();
        ReflectionTestUtils.setField(customer, "shopId", shopId);
        ReflectionTestUtils.setField(customer, "id", id);
        ReflectionTestUtils.setField(customer, "name", "Awa");
        ReflectionTestUtils.setField(customer, "phone", phone);
        ReflectionTestUtils.setField(customer, "email", email);
        ReflectionTestUtils.setField(customer, "currency", "XOF");
        ReflectionTestUtils.setField(customer, "smsMarketingConsent", true);
        when(customers.findById(new ShopCustomerKey(shopId, id))).thenReturn(Optional.of(customer));
        when(customers.saveAndFlush(customer)).thenReturn(customer);
        return customer;
    }

    private <T> T inShop(java.util.function.Supplier<T> work) {
        return ShopContext.run(shopId, work);
    }

    private static Reason reasonOf(Throwable thrown) {
        return ((CustomerRejectedException) thrown).reason();
    }

    @Test
    void listingSearchesAndCapsThePageSize() {
        ShopCustomer customer = stored("+2250700000001", null);
        when(customers.search(any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(customer), PageRequest.of(1, 100), 101));

        CustomerPage page = inShop(() -> merchant.list("awa", 1, 5000));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(customers).search(any(), any(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
        assertThat(page.items()).hasSize(1);
        assertThat(page.items().getFirst().phone()).isEqualTo("+2250700000001");
        assertThat(page.totalItems()).isEqualTo(101);
        assertThat(page.totalPages()).isEqualTo(2);
    }

    @Test
    void theNegativePageIsTheFirstOne() {
        when(customers.search(any(), any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        inShop(() -> merchant.list(null, -3, 0));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(customers).search(any(), any(), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(1);
    }

    @Test
    void theRecordShowsAddressesAndOrders() {
        stored("+2250700000001", null);
        CustomerAddress address = new CustomerAddress();
        ReflectionTestUtils.setField(address, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(address, "area", "Cocody");
        ReflectionTestUtils.setField(address, "district", "Riviera 2");
        ReflectionTestUtils.setField(address, "landmark", "");
        ReflectionTestUtils.setField(address, "useCount", 2);
        when(addresses.findByShopCustomerIdOrderByLastUsedAtDesc(id)).thenReturn(List.of(address));
        when(orders.findByShopCustomerIdOrderByCreatedAtDescIdDesc(any(), any()))
                .thenReturn(new PageImpl<>(List.of()));

        CustomerDetail detail = inShop(() -> merchant.get(id));

        assertThat(detail.customer().id()).isEqualTo(id);
        assertThat(detail.customer().erased()).isFalse();
        assertThat(detail.addresses()).singleElement().satisfies(a -> {
            assertThat(a.area()).isEqualTo("Cocody");
            assertThat(a.landmark()).as("pas de repère : absent").isNull();
            assertThat(a.useCount()).isEqualTo(2);
        });
        assertThat(detail.orders()).isEmpty();
    }

    @Test
    void anUnknownCustomerIsNotFound() {
        assertThatThrownBy(() -> inShop(() -> merchant.get(UUID.randomUUID())))
                .isInstanceOf(CustomerRejectedException.class)
                .satisfies(e -> assertThat(reasonOf(e)).isEqualTo(Reason.NOT_FOUND));
    }

    @Test
    void theMerchantCorrectsTheNameAndTheEmail() {
        ShopCustomer customer = stored("+2250700000001", null);
        when(customers.findIdByEmail(shopId, "awa@example.com")).thenReturn(Optional.empty());

        CustomerResponse updated =
                inShop(() -> merchant.update(id, new CustomerRequest("  Awa Koné ", " Awa@Example.com ")));

        assertThat(updated.name()).isEqualTo("Awa Koné");
        assertThat(updated.email()).isEqualTo("awa@example.com");
        assertThat(customer.getEmail()).isEqualTo("awa@example.com");
    }

    @Test
    void anEmailOfAnotherCustomerIsRefused() {
        stored("+2250700000001", null);
        when(customers.findIdByEmail(shopId, "awa@example.com")).thenReturn(Optional.of(UUID.randomUUID()));

        assertThatThrownBy(() -> inShop(() -> merchant.update(id, new CustomerRequest("Awa", "awa@example.com"))))
                .satisfies(e -> assertThat(reasonOf(e)).isEqualTo(Reason.EMAIL_TAKEN));
        verify(customers, never()).saveAndFlush(any());
    }

    @Test
    void aRaceOnTheEmailIsCaughtByTheUniqueIndex() {
        stored("+2250700000001", null);
        when(customers.findIdByEmail(any(), any())).thenReturn(Optional.empty());
        when(customers.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uq"));

        assertThatThrownBy(() -> inShop(() -> merchant.update(id, new CustomerRequest("Awa", "awa@example.com"))))
                .satisfies(e -> assertThat(reasonOf(e)).isEqualTo(Reason.EMAIL_TAKEN));
    }

    @Test
    void invalidFieldsAreNamed() {
        stored("+2250700000001", null);

        assertThatThrownBy(() -> inShop(() -> merchant.update(id, new CustomerRequest("x".repeat(121), "pas-un-mail"))))
                .satisfies(e -> {
                    assertThat(reasonOf(e)).isEqualTo(Reason.INVALID);
                    assertThat(((CustomerRejectedException) e).fields()).containsExactly("name", "email");
                });
    }

    @Test
    void aCustomerWithoutPhoneKeepsItsEmail() {
        stored(null, "awa@example.com");

        assertThatThrownBy(() -> inShop(() -> merchant.update(id, new CustomerRequest("Awa", null))))
                .satisfies(e -> {
                    assertThat(reasonOf(e)).isEqualTo(Reason.INVALID);
                    assertThat(((CustomerRejectedException) e).fields()).containsExactly("email");
                });
    }

    @Test
    void anErasedCustomerCannotBeEdited() {
        ShopCustomer customer = stored("+2250700000001", null);
        customer.erase(NOW);

        assertThatThrownBy(() -> inShop(() -> merchant.update(id, new CustomerRequest("Awa", null))))
                .satisfies(e -> assertThat(reasonOf(e)).isEqualTo(Reason.ERASED));
    }

    @Test
    void theMerchantRevokesButNeverGrantsAConsent() {
        ShopCustomer customer = stored("+2250700000001", null);

        CustomerResponse revoked = inShop(() -> merchant.revokeConsents(id, new ConsentRevocationRequest(false, null)));

        assertThat(revoked.smsMarketingConsent()).isFalse();
        assertThat(customer.getSmsConsentChangedAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> inShop(() -> merchant.revokeConsents(id, new ConsentRevocationRequest(true, null))))
                .satisfies(e ->
                        assertThat(((CustomerRejectedException) e).fields()).containsExactly("sms"));
        assertThatThrownBy(() -> inShop(() -> merchant.revokeConsents(id, new ConsentRevocationRequest(null, null))))
                .satisfies(e ->
                        assertThat(((CustomerRejectedException) e).fields()).containsExactly("body"));
    }

    @Test
    void erasingScrubsTheOrdersTheAddressesAndTheLinkAndLogsWithoutPersonalData() {
        ShopCustomer customer = stored("+2250700000001", "awa@example.com");
        when(customers.anonymizeOrders(shopId, id, ErasedCustomer.PHONE)).thenReturn(4);
        when(customers.deleteAddresses(shopId, id)).thenReturn(2);

        CustomerErasureResponse result = inShop(() -> merchant.erase(id));

        assertThat(result).isEqualTo(new CustomerErasureResponse(id, NOW, 4, 2));
        assertThat(customer.isErased()).isTrue();
        assertThat(customer.getPhone()).isNull();
        verify(customers).anonymizeRedemptions(shopId, id, ErasedCustomer.PHONE);
        verify(customers).deleteAccountLinks(shopId, id);
        verify(blockedPhones).forget("+2250700000001");
        verify(customers)
                .logErasure(
                        any(),
                        any(),
                        any(),
                        org.mockito.ArgumentMatchers.eq(4),
                        org.mockito.ArgumentMatchers.eq(2),
                        any());
    }

    @Test
    void anOrderInProgressBlocksTheErasure() {
        ShopCustomer customer = stored("+2250700000001", null);
        when(orders.existsByShopCustomerIdAndStatusIn(id, OrderStatus.IN_PROGRESS))
                .thenReturn(true);

        assertThatThrownBy(() -> inShop(() -> merchant.erase(id)))
                .satisfies(e -> assertThat(reasonOf(e)).isEqualTo(Reason.ORDERS_IN_PROGRESS));

        assertThat(customer.isErased()).isFalse();
        verify(customers, never()).anonymizeOrders(any(), any(), any());
        verify(customers, never()).deleteTrackingTokens(any(), any());
        verify(outbox, never()).save(any());
    }

    @Test
    void theErasureIsAnnouncedByBatchesOfFiveHundredOrders() {
        stored("+2250700000001", null);
        List<UUID> orderIds =
                java.util.stream.Stream.generate(UUID::randomUUID).limit(501).toList();
        when(customers.findOrderIds(shopId, id)).thenReturn(orderIds);

        inShop(() -> merchant.erase(id));

        verify(customers).deleteTrackingTokens(shopId, id);
        ArgumentCaptor<OrderEvent> events = ArgumentCaptor.forClass(OrderEvent.class);
        verify(outbox, org.mockito.Mockito.times(2)).save(events.capture());
        assertThat(events.getAllValues()).allSatisfy(event -> {
            assertThat(event.getType()).isEqualTo("commerce.customer.erased");
            assertThat(event.getPayload()).containsOnlyKeys("shopCustomerId", "orderIds");
        });
        assertThat(events.getAllValues())
                .extracting(event -> ((List<?>) event.getPayload().get("orderIds")).size())
                .containsExactly(500, 1);
    }

    @Test
    void erasingTwiceChangesNothing() {
        ShopCustomer customer = stored("+2250700000001", null);
        customer.erase(NOW.minusSeconds(3600));
        when(customers.countOrders(shopId, id)).thenReturn(4);

        CustomerErasureResponse result = inShop(() -> merchant.erase(id));

        assertThat(result).isEqualTo(new CustomerErasureResponse(id, NOW.minusSeconds(3600), 4, 0));
        verify(customers, never()).anonymizeOrders(any(), any(), any());
        verify(outbox, never()).save(any());
        verify(customers, never())
                .logErasure(
                        any(),
                        any(),
                        any(),
                        org.mockito.ArgumentMatchers.anyInt(),
                        org.mockito.ArgumentMatchers.anyInt(),
                        any());
    }

    @Test
    void theExportListsEveryOrderPage() {
        stored("+2250700000001", null);
        when(orders.findByShopCustomerIdOrderByCreatedAtDescIdDesc(any(), any()))
                .thenReturn(new PageImpl<>(List.of()));

        CustomerExport export = inShop(() -> merchant.export(id));

        assertThat(export.exportedAt()).isEqualTo(NOW);
        assertThat(export.customer().id()).isEqualTo(id);
        assertThat(export.orders()).isEmpty();
    }
}
