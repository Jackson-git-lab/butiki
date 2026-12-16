package ci.butiki.payments.refund;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class RefundBlockedReasonTest {

    @Test
    void onlyACorrectableCauseCanBeRestartedByTheOwner() {
        assertThat(Arrays.stream(RefundBlockedReason.values()).filter(RefundBlockedReason::retryable))
                .containsExactlyInAnyOrder(
                        RefundBlockedReason.ACCOUNT_NOT_READY,
                        RefundBlockedReason.INSUFFICIENT_BALANCE,
                        RefundBlockedReason.TRANSFER_REFUSED,
                        RefundBlockedReason.FAILED_TOO_OFTEN);
    }
}
