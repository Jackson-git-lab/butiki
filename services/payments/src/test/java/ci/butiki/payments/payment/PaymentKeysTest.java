package ci.butiki.payments.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ci.butiki.payments.account.MerchantKeys;
import ci.butiki.payments.account.PlatformAccounts;
import ci.butiki.payments.jeko.ApiCredentials;
import ci.butiki.payments.jeko.MerchantKey;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La clé vient de ce que le paiement paie : un abonnement n'est jamais encaissé dans le magasin d'un commerçant. */
class PaymentKeysTest {

    private static final MerchantKey SHOP_KEY =
            new MerchantKey(new ApiCredentials("id-marchand", "cle-marchande"), "magasin-marchand");
    private static final MerchantKey BUTIKI_KEY =
            new MerchantKey(new ApiCredentials("id-butiki", "cle-butiki"), "magasin-butiki");

    private final MerchantKeys merchants = mock(MerchantKeys.class);
    private final PlatformAccounts platform = mock(PlatformAccounts.class);
    private final PaymentKeys keys = new PaymentKeys(merchants, platform);

    private static Payment payment(Purpose purpose) {
        var payment = Payment.attempt(UUID.randomUUID(), UUID.randomUUID(), 1);
        payment.purpose = purpose;
        payment.platformCountry = purpose == Purpose.SUBSCRIPTION ? "CI" : null;
        return payment;
    }

    private void accounts(Payment payment) {
        when(merchants.find(payment.shopId))
                .thenReturn(Optional.of(new MerchantKeys.Merchant("CI", true, SHOP_KEY, "contact", null)));
        when(platform.find("CI"))
                .thenReturn(Optional.of(new PlatformAccounts.Platform("CI", "XOF", BUTIKI_KEY, 150, 150)));
    }

    @Test
    void aSubscriptionNeverUsesTheKeyOfAMerchant() {
        var payment = payment(Purpose.SUBSCRIPTION);
        accounts(payment);

        assertThat(keys.forRequest(payment)).contains(BUTIKI_KEY);
        assertThat(keys.forCheck(payment)).contains(BUTIKI_KEY);

        verifyNoInteractions(merchants);
    }

    @Test
    void anOrderNeverUsesTheKeyOfButiki() {
        var payment = payment(Purpose.ORDER);
        accounts(payment);

        assertThat(keys.forRequest(payment)).contains(SHOP_KEY);
        assertThat(keys.forCheck(payment)).contains(SHOP_KEY);

        verifyNoInteractions(platform);
    }

    @Test
    void aClosingShopTakesNoNewPaymentButStillReadsTheOldOnes() {
        var payment = payment(Purpose.ORDER);
        accounts(payment);
        when(merchants.closing(payment.shopId)).thenReturn(true);

        assertThat(keys.forRequest(payment)).isEmpty();
        assertThat(keys.forCheck(payment)).contains(SHOP_KEY);
    }

    @Test
    void aSubscriptionWithoutAccountOfButikiCannotBePaidEvenIfTheMerchantCan() {
        var payment = payment(Purpose.SUBSCRIPTION);
        accounts(payment);
        when(platform.find("CI")).thenReturn(Optional.empty());

        assertThat(keys.forRequest(payment)).isEmpty();
        assertThat(keys.forCheck(payment)).isEmpty();
        verifyNoInteractions(merchants);
    }

    @Test
    void anOrderOfAMerchantNotReadyIsOnlyReadNotRequested() {
        var payment = payment(Purpose.ORDER);
        when(merchants.find(payment.shopId))
                .thenReturn(Optional.of(new MerchantKeys.Merchant("CI", false, SHOP_KEY, "contact", null)));

        assertThat(keys.forRequest(payment)).isEmpty();
        assertThat(keys.forCheck(payment)).contains(SHOP_KEY);
        verify(merchants, org.mockito.Mockito.times(2)).find(any());
        verifyNoInteractions(platform);
    }
}
