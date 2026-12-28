package ci.butiki.payments.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.Period;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class PayerTracePurgeTest {

    @Test
    void cutoffIsThreeCalendarYearsBeforeNow() {
        var store = mock(PaymentStore.class);
        // Le 29 février : trois ans plus tôt tombe le 28.
        var clock = Clock.fixed(Instant.parse("2028-02-29T12:00:00Z"), ZoneOffset.UTC);
        var job =
                new PaymentCheckJob(mock(Payments.class), store, null, new PrivacyProperties(Period.ofYears(3)), clock);

        job.anonymizePayers();

        verify(store).anonymizePayers(Instant.parse("2025-02-28T12:00:00Z"));
    }

    @Test
    void retentionMustBePositive() {
        assertThatThrownBy(() -> new PrivacyProperties(Period.ZERO)).hasMessageContaining("payer-trace-retention");
        assertThat(new PrivacyProperties(Period.ofYears(3)).payerTraceRetention())
                .isEqualTo(Period.ofYears(3));
    }
}
