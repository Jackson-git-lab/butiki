package ci.butiki.identity.otp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PayoutNumberCodeTest {

    private static final String PHONE = "+2250701020304";

    @Test
    void codeIsBoundToTheShopAndFitsInOneSms() {
        OtpProperties properties = mock(OtpProperties.class);
        when(properties.hmacKey()).thenReturn("cle-de-test-assez-longue");
        when(properties.codeTtl()).thenReturn(Duration.ofMinutes(5));
        when(properties.resendDelay()).thenReturn(Duration.ofSeconds(60));
        when(properties.window()).thenReturn(Duration.ofHours(1));
        when(properties.maxSendsPerAddress()).thenReturn(5);
        OtpStore store = mock(OtpStore.class);
        when(store.startResendDelay(anyString(), any())).thenReturn(true);
        // Mockito rendrait une durée nulle, lue comme un blocage en cours.
        when(store.remaining(anyString())).thenReturn(null);
        var sms = new StringBuilder();
        var service = new OtpService(
                properties,
                store,
                new OtpHasher(properties),
                (phone, text) -> sms.append(text),
                null,
                null,
                null,
                null,
                null,
                null,
                null);
        UUID shop = UUID.randomUUID();

        service.requestPayoutNumberCode(shop, UUID.randomUUID(), PHONE, Locale.FRENCH);

        var key = ArgumentCaptor.forClass(String.class);
        verify(store).saveCode(key.capture(), anyString(), any());
        assertThat(key.getValue()).startsWith("payout:" + shop + ":");
        assertThat(sms.toString()).hasSizeLessThanOrEqualTo(160);
        // Le code d'une autre boutique, comme celui d'une connexion, est introuvable.
        assertThatThrownBy(() -> service.verifyPayoutNumberCode(UUID.randomUUID(), UUID.randomUUID(), PHONE, "123456"))
                .isInstanceOf(OtpRejectedException.class);
    }
}
