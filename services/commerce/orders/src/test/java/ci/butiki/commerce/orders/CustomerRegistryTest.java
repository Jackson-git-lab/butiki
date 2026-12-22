package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CustomerRegistryTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");
    private static final String PHONE = "+2250700000001";

    private final ShopCustomerRepository customers = mock(ShopCustomerRepository.class);
    private final CustomerRegistry registry = new CustomerRegistry(customers);
    private final UUID shopId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();

    private UUID reconcile(Customer buyer, String email, boolean smsConsent) {
        return ShopContext.run(shopId, () -> registry.reconcile(buyer, email, "XOF", smsConsent, "2026-12", NOW));
    }

    @Test
    void aKnownPhoneIsReusedWithoutCreatingADuplicate() {
        when(customers.findIdByPhone(shopId, PHONE)).thenReturn(Optional.of(customerId));

        UUID id = reconcile(new Customer(null, PHONE, "Awa"), null, false);

        assertThat(id).isEqualTo(customerId);
        verify(customers, never()).insertByPhone(any(), any(), any(), any(), any());
        verify(customers).fillContact(shopId, customerId, "Awa", PHONE, null);
        verify(customers, never()).grantSmsConsent(any(), any(), any(), any());
        verify(customers, never()).linkAccount(any(), any(), any());
    }

    @Test
    void aNewPhoneCreatesTheCustomerInTheShopCurrency() {
        UUID created = UUID.randomUUID();
        when(customers.findIdByPhone(shopId, PHONE)).thenReturn(Optional.empty());
        when(customers.insertByPhone(eq(shopId), any(), eq(PHONE), eq("Awa"), eq("XOF")))
                .thenReturn(List.of(created));

        assertThat(reconcile(new Customer(null, PHONE, " Awa "), null, false)).isEqualTo(created);
    }

    @Test
    void aBlankNameIsStoredAsNothing() {
        when(customers.insertByPhone(eq(shopId), any(), eq(PHONE), eq(null), eq("XOF")))
                .thenReturn(List.of(customerId));

        reconcile(new Customer(null, PHONE, "  "), null, false);

        verify(customers).fillContact(shopId, customerId, null, PHONE, null);
    }

    @Test
    void theEmailMatchesWhenThePhoneIsUnknown() {
        when(customers.findIdByPhone(shopId, PHONE)).thenReturn(Optional.empty());
        when(customers.findIdByEmail(shopId, "awa@example.com")).thenReturn(Optional.of(customerId));

        UUID id = reconcile(new Customer(null, PHONE, "Awa"), "awa@example.com", false);

        assertThat(id).isEqualTo(customerId);
        verify(customers, never()).insertByPhone(any(), any(), any(), any(), any());
        verify(customers).fillContact(shopId, customerId, "Awa", PHONE, "awa@example.com");
    }

    @Test
    void thePhoneWinsOverTheEmail() {
        when(customers.findIdByPhone(shopId, PHONE)).thenReturn(Optional.of(customerId));

        reconcile(new Customer(null, PHONE, "Awa"), "awa@example.com", false);

        verify(customers, never()).findIdByEmail(any(), anyString());
    }

    @Test
    void theLinkedAccountWinsAndIsNotLinkedTwice() {
        when(customers.findIdByAccount(shopId, accountId)).thenReturn(Optional.of(customerId));

        UUID id = reconcile(new Customer(accountId, PHONE, "Awa"), null, true);

        assertThat(id).isEqualTo(customerId);
        verify(customers, never()).findIdByPhone(any(), any());
        verify(customers).grantSmsConsent(shopId, customerId, NOW, "2026-12");
        verify(customers).linkAccount(shopId, accountId, customerId);
    }

    @Test
    void anAccountWithoutLinkFallsBackToThePhoneAndGetsLinked() {
        when(customers.findIdByAccount(shopId, accountId)).thenReturn(Optional.empty());
        when(customers.findIdByPhone(shopId, PHONE)).thenReturn(Optional.of(customerId));

        reconcile(new Customer(accountId, PHONE, "Awa"), null, false);

        verify(customers).linkAccount(shopId, accountId, customerId);
    }

    @Test
    void reconcilingNeedsAShop() {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> registry.reconcile(new Customer(null, PHONE, null), null, "XOF", false, null, NOW))
                .isInstanceOf(ci.butiki.commerce.tenancy.NoShopSelectedException.class);
        verifyNoInteractions(customers);
    }

    @Test
    void onlyAHomeAddressIsRemembered() {
        ShopContext.run(shopId, () -> {
            registry.rememberAddress(customerId, null);
            registry.rememberAddress(customerId, DeliveryAddress.pickup());
            registry.rememberAddress(
                    customerId, DeliveryAddress.home(" Cocody ", "Riviera 2", "portail bleu", "Abidjan", "2 h"));
            registry.rememberAddress(customerId, DeliveryAddress.home("Cocody", "Angré", null, null, null));
        });

        verify(customers)
                .rememberAddress(eq(shopId), any(), eq(customerId), eq("Cocody"), eq("Riviera 2"), eq("portail bleu"));
        verify(customers).rememberAddress(eq(shopId), any(), eq(customerId), eq("Cocody"), eq("Angré"), eq(""));
    }

    @Test
    void countersAreRefreshedOnlyForAnOrderWithACustomer() {
        Order withCustomer = mock(Order.class);
        when(withCustomer.getShopId()).thenReturn(shopId);
        when(withCustomer.getShopCustomerId()).thenReturn(customerId);
        Order without = mock(Order.class);

        registry.refreshStats(withCustomer);
        registry.refreshStats(without);

        verify(customers).refreshStats(shopId, customerId);
        verify(customers, org.mockito.Mockito.times(1)).refreshStats(any(), any());
    }
}
