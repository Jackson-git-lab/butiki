package ci.butiki.payments.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import ci.butiki.payments.jeko.OperationStatus;
import ci.butiki.payments.review.ReviewRejectedException.Reason;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class ReviewRulesTest {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");
    private static final ReviewRequest CHECK = new ReviewRequest(ReviewDecision.CHECK, null, "motif");
    private static final ReviewRequest NOT_SENT = new ReviewRequest(ReviewDecision.NOT_SENT, null, "motif");

    private final ReviewRules rules =
            new ReviewRules(new ReviewProperties(Duration.ofHours(24)), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void theAgeCountsFromTheLastSending() {
        Instant old = NOW.minus(Duration.ofDays(3));

        assertThatCode(() -> rules.checkAge(NOT_SENT, old, null)).doesNotThrowAnyException();
        assertThatCode(() -> rules.checkAge(NOT_SENT, old, NOW.minus(Duration.ofHours(24))))
                .doesNotThrowAnyException();
        assertThat(refusal(() -> rules.checkAge(NOT_SENT, old, NOW.minus(Duration.ofHours(23)))))
                .isEqualTo(Reason.TOO_EARLY);
        assertThat(refusal(() -> rules.checkAge(NOT_SENT, null, null))).isEqualTo(Reason.TOO_EARLY);
        assertThatCode(() -> rules.checkAge(CHECK, NOW, NOW)).doesNotThrowAnyException();
    }

    @Test
    void onlyACompleteAndEmptyReadingMeansAbsent() {
        assertThat(rules.judge(NOT_SENT, true, false, null)).isEqualTo(Observed.ABSENT);
        assertThat(refusal(() -> rules.judge(NOT_SENT, false, false, null))).isEqualTo(Reason.PROVIDER_UNAVAILABLE);
        assertThat(refusal(() -> rules.judge(NOT_SENT, false, true, null))).isEqualTo(Reason.TRANSFER_FOUND);
        for (OperationStatus status : OperationStatus.values()) {
            assertThat(refusal(() -> rules.judge(NOT_SENT, true, false, status)))
                    .isEqualTo(Reason.TRANSFER_FOUND);
            assertThat(rules.judge(CHECK, true, false, status)).hasToString(status.name());
        }
        assertThat(refusal(() -> rules.judge(CHECK, false, true, null))).isEqualTo(Reason.TRANSFER_MISMATCH);
        assertThat(refusal(() -> rules.judge(CHECK, false, false, null))).isEqualTo(Reason.PROVIDER_UNAVAILABLE);
    }

    @Test
    void aRequestIsCheckedAndCleaned() {
        assertThat(new ReviewRequest(ReviewDecision.CHECK, "  ", "  lu  chez Jèko ").checked())
                .isEqualTo(new ReviewRequest(ReviewDecision.CHECK, null, "lu  chez Jèko"));
        assertThat(refusal(() -> new ReviewRequest(null, null, "motif").checked()))
                .isEqualTo(Reason.INVALID_DECISION);
        assertThat(refusal(() -> new ReviewRequest(ReviewDecision.NOT_SENT, "wth-1", "motif").checked()))
                .isEqualTo(Reason.INVALID_DECISION);
        assertThat(refusal(() -> new ReviewRequest(ReviewDecision.CHECK, "../x", "motif").checked()))
                .isEqualTo(Reason.TRANSFER_MISMATCH);
        for (String reason : new String[] {null, " ab ", "x".repeat(501)}) {
            assertThat(refusal(() -> new ReviewRequest(ReviewDecision.CHECK, null, reason).checked()))
                    .isEqualTo(Reason.INVALID_REASON);
        }
    }

    private static Reason refusal(ThrowingCallable call) {
        return catchThrowableOfType(ReviewRejectedException.class, call).reason();
    }
}
