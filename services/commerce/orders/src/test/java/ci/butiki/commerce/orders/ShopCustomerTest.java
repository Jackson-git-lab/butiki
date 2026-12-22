package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ShopCustomerTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");

    private ShopCustomer customer() {
        ShopCustomer customer = new ShopCustomer();
        ReflectionTestUtils.setField(customer, "name", "Awa");
        ReflectionTestUtils.setField(customer, "phone", "+2250700000001");
        ReflectionTestUtils.setField(customer, "email", "awa@example.com");
        ReflectionTestUtils.setField(customer, "smsMarketingConsent", true);
        ReflectionTestUtils.setField(customer, "emailMarketingConsent", true);
        ReflectionTestUtils.setField(customer, "ordersCount", 3);
        return customer;
    }

    @Test
    void revokingOnlyTouchesTheRequestedChannelsThatWereGranted() {
        ShopCustomer customer = customer();

        ReflectionTestUtils.setField(customer, "smsConsentVersion", "2026-12");

        customer.revokeConsents(true, false, NOW);

        assertThat(customer.isSmsMarketingConsent()).isFalse();
        assertThat(customer.getSmsConsentVersion())
                .as("preuve retirée avec le consentement")
                .isNull();
        assertThat(customer.getSmsConsentChangedAt()).isEqualTo(NOW);
        assertThat(customer.isEmailMarketingConsent()).isTrue();
        assertThat(customer.getEmailConsentChangedAt()).isNull();

        customer.revokeConsents(true, true, NOW.plusSeconds(60));

        assertThat(customer.getSmsConsentChangedAt())
                .as("déjà retiré : la date ne bouge pas")
                .isEqualTo(NOW);
        assertThat(customer.isEmailMarketingConsent()).isFalse();
        assertThat(customer.getEmailConsentChangedAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    void erasingRemovesTheIdentityAndTheConsentsButKeepsTheCounters() {
        ShopCustomer customer = customer();

        customer.erase(NOW);

        assertThat(customer.isErased()).isTrue();
        assertThat(customer.getErasedAt()).isEqualTo(NOW);
        assertThat(customer.getName()).isNull();
        assertThat(customer.getPhone()).isNull();
        assertThat(customer.getEmail()).isNull();
        assertThat(customer.isSmsMarketingConsent()).isFalse();
        assertThat(customer.isEmailMarketingConsent()).isFalse();
        assertThat(customer.getOrdersCount()).isEqualTo(3);
    }

    @Test
    void erasedPhoneIsRecognizedAndKeepsTheInternationalFormat() {
        assertThat(ErasedCustomer.isErased(ErasedCustomer.PHONE)).isTrue();
        assertThat(ErasedCustomer.isErased("+2250700000001")).isFalse();
        assertThat(new Customer(null, ErasedCustomer.PHONE, null).phone()).isEqualTo(ErasedCustomer.PHONE);
    }
}
