package ci.butiki.payments.admin;

import static ci.butiki.payments.admin.AdminPaymentController.DEFAULT_PERIOD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import ci.butiki.payments.payment.PaymentStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Période lue, bornes des pages et filtres refusés, sans base. */
class AdminPaymentControllerTest {

    private static final Instant NOW = Instant.parse("2026-06-15T12:00:00Z");

    private final AdminPayments payments = mock(AdminPayments.class);
    private final AdminPaymentController controller =
            new AdminPaymentController(payments, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void withoutShopOrOrderOnlyTheLastThirtyDaysAreRead() {
        controller.transactions(null, " ", null, null, null, null, 50, 0);

        verify(payments).transactions(null, null, null, null, NOW.minus(DEFAULT_PERIOD), null, 50, 0);
    }

    @Test
    void aShopAnOrderOrAMismatchIsReadWhateverItsDate() {
        UUID shop = UUID.randomUUID();
        controller.transactions(shop, null, null, null, null, null, 50, 0);
        controller.transactions(null, " CA-1 ", null, null, null, null, 50, 0);
        controller.transactions(null, null, PaymentStatus.AMOUNT_MISMATCH, null, null, null, 50, 0);

        verify(payments).transactions(shop, null, null, null, null, null, 50, 0);
        verify(payments).transactions(null, "CA-1", null, null, null, null, 50, 0);
        verify(payments).transactions(null, null, PaymentStatus.AMOUNT_MISMATCH, null, null, null, 50, 0);
    }

    @Test
    void thePageStaysWithinItsBounds() {
        UUID shop = UUID.randomUUID();
        controller.transactions(shop, null, null, null, null, null, 1000, -5);
        controller.payouts(null, null, null, 0, -1);

        verify(payments).transactions(shop, null, null, null, null, null, 100, 0);
        verify(payments).payouts(null, null, null, 1, 0);
    }

    @Test
    void aPeriodTooLongOrReversedIsRefused() {
        Instant tooOld = NOW.minus(AdminPaymentController.MAX_PERIOD).minus(Duration.ofSeconds(1));

        assertThatThrownBy(() -> controller.transactions(null, null, null, null, tooOld, null, 50, 0))
                .isInstanceOf(AdminPaymentErrors.InvalidFilterException.class);
        assertThatThrownBy(() -> controller.transactions(null, null, null, null, NOW, tooOld, 50, 0))
                .isInstanceOf(AdminPaymentErrors.InvalidFilterException.class);
        assertThatThrownBy(() -> controller.platformPayouts("civ", null, 50, 0))
                .isInstanceOf(AdminPaymentErrors.InvalidFilterException.class);
        verifyNoInteractions(payments);
    }

    @Test
    void answersAreNeverCached() {
        assertThat(controller.summary().getHeaders().getCacheControl()).isEqualTo("no-store");
    }
}
