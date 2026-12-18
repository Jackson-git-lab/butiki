package ci.butiki.commerce.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ci.butiki.commerce.payment.OnlineCharge;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class OnlinePaymentsTest {

    private final UUID shopId = UUID.randomUUID();
    private final ShopCountries countries = mock(ShopCountries.class);
    private final OnlinePaymentStatuses statuses = mock(OnlinePaymentStatuses.class);

    private static OnlinePaymentProperties.Terms terms(String currency, long min, long max) {
        return new OnlinePaymentProperties.Terms(List.of(PaymentMethod.WAVE), currency, 250, 150, min, max);
    }

    private static OnlinePaymentProperties properties(Country country, OnlinePaymentProperties.Terms terms) {
        return new OnlinePaymentProperties(Map.of(country, terms), "cle", "butiki.ci");
    }

    @Test
    void offeredOnlyInAnOpenCountryWhenTheAccountIsReady() {
        var payments = new OnlinePayments(properties(Country.CM, terms("XAF", 100, 1_000_000)), countries, statuses);
        when(countries.of(shopId)).thenReturn(Country.CM);
        when(statuses.of(shopId)).thenReturn(OnlinePaymentStatus.READY);

        assertThat(payments.terms(shopId))
                .hasValueSatisfying(t -> assertThat(t.currency()).isEqualTo("XAF"));

        when(countries.of(shopId)).thenReturn(Country.CI);
        assertThat(payments.terms(shopId)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(
            value = OnlinePaymentStatus.class,
            names = {"NONE", "PENDING", "SUSPENDED"})
    void notOfferedWhileTheAccountIsNotReady(OnlinePaymentStatus status) {
        var payments = new OnlinePayments(properties(Country.SN, terms("XOF", 100, 1_000_000)), countries, statuses);
        when(countries.of(shopId)).thenReturn(Country.SN);
        when(statuses.of(shopId)).thenReturn(status);

        assertThat(payments.terms(shopId)).isEmpty();
    }

    @Test
    void chargesOnlyWithinTheAcceptedAmountsFeesIncluded() {
        var terms = terms("XOF", 105, 10_411);

        assertThat(terms.charge(100)).contains(new OnlineCharge(5, 105, 250, 150));
        assertThat(terms.charge(10_000)).contains(new OnlineCharge(411, 10_411, 250, 150));
        assertThat(terms.charge(99)).isEmpty();
        assertThat(terms.charge(10_001)).isEmpty();
    }

    @Test
    void theCurrencyMustBeTheOneOfTheCountry() {
        assertThatThrownBy(() -> properties(Country.CM, terms("XOF", 100, 1_000)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("butiki.payments.online.CM.currency")
                .hasMessageContaining("XAF");
    }

    @ParameterizedTest
    @CsvSource({
        "-1, 150, 100, 1000",
        "10000, 150, 100, 1000",
        "250, 10000, 100, 1000",
        "250, -1, 100, 1000",
        "250, 150, 0, 1000",
        "250, 150, 100, 99"
    })
    void incoherentTermsAreRefused(int collection, int payout, long min, long max) {
        assertThatThrownBy(() -> new OnlinePaymentProperties.Terms(
                        List.of(PaymentMethod.WAVE), "XOF", collection, payout, min, max))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cashOnDeliveryIsNotAnOnlineMethod() {
        assertThatThrownBy(() -> new OnlinePaymentProperties.Terms(
                        List.of(PaymentMethod.CASH_ON_DELIVERY), "XOF", 250, 150, 100, 1_000))
                .isInstanceOf(IllegalStateException.class);
    }

    /** Exemple partagé avec Paiements, qui refait le même calcul. */
    @Test
    void paymentTokenOfAnOrder() {
        var tokens = new PaymentTokens(properties(Country.CI, terms("XOF", 100, 1_000)));
        UUID order = UUID.fromString("01938a6e-7c19-7000-8000-00000000abcd");

        assertThat(tokens.issue(order)).isEqualTo("AZOKbnwZcACAAAAAAACrzQ.nYzvEn2_AvQysXFksEC52w");
    }
}
