package ci.butiki.payments.payout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.payments.account.MerchantKeys;
import ci.butiki.payments.jeko.ApiCredentials;
import ci.butiki.payments.jeko.JekoException;
import ci.butiki.payments.jeko.JekoMerchant;
import ci.butiki.payments.jeko.MerchantKey;
import ci.butiki.payments.jeko.Money;
import ci.butiki.payments.jeko.OperationStatus;
import ci.butiki.payments.jeko.Transaction;
import ci.butiki.payments.jeko.Transfer;
import ci.butiki.payments.payment.CancelledOrders;
import ci.butiki.payments.review.Observed;
import ci.butiki.payments.review.ReviewDecision;
import ci.butiki.payments.review.ReviewRejectedException;
import ci.butiki.payments.review.ReviewRequest;
import ci.butiki.payments.review.ReviewRules;
import ci.butiki.payments.review.Reviewer;
import ci.butiki.payments.review.TransferKind;
import ci.butiki.payments.review.TransferReviews;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Règles d'argent du reversement au sort incertain, sans base : jamais deux transferts pour la même somme. */
class PayoutsReviewTest {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");
    private static final UUID SHOP = UUID.randomUUID();
    private static final UUID ID = UUID.randomUUID();
    private static final String REFERENCE = "ancien-essai";
    private static final MerchantKey KEY = new MerchantKey(new ApiCredentials("id", "cle"), "magasin");
    private static final Reviewer REVIEWER = new Reviewer(UUID.randomUUID(), null);

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final PayoutStore store = mock();
    private final JekoMerchant jeko = mock();
    private final TransferReviews reviews = mock();
    private final ReviewRules rules = mock();
    private final MerchantKeys merchants = mock();

    private Payouts service;
    private Payout subject;
    private PayoutAttempt attempt;

    @BeforeEach
    void inReview() {
        service = new Payouts(
                store,
                mock(CancelledOrders.class),
                jeko,
                merchants,
                reviews,
                rules,
                new PayoutProperties(
                        List.of(Duration.ofMinutes(1)),
                        List.of(Duration.ofMinutes(1)),
                        Duration.ofMinutes(30),
                        Duration.ofMinutes(30),
                        Duration.ofMinutes(5)),
                clock);
        when(merchants.find(SHOP))
                .thenReturn(Optional.of(new MerchantKeys.Merchant("CI", true, KEY, "contact-1", null)));
        subject = new Payout(SHOP, ID, 1);
        subject.orderId = UUID.randomUUID();
        subject.orderNumber = "CA-0001";
        subject.amount = 10_000;
        subject.currency = "XOF";
        subject.status = PayoutStatus.BLOCKED;
        subject.blockedReason = BlockedReason.REVIEW_REQUIRED;
        subject.attemptCount = 1;
        attempt = new PayoutAttempt(1, REFERENCE, "contact-1", 10_000, NOW.minus(Duration.ofDays(2)));
        attempt.maybeSent = true;
        subject.attempt = attempt;
        when(store.find(SHOP, ID)).thenReturn(Optional.of(subject));
        when(store.claim(any(), any(), any())).thenReturn(Optional.of(subject));
        when(store.claimDue(any())).thenReturn(Optional.of(subject));
        when(jeko.findTransfer(any(), any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void aCheckAppliesWhatJekoAnswers() {
        found(OperationStatus.SUCCESS);
        when(rules.judge(any(), eq(true), eq(false), any())).thenReturn(Observed.SUCCESS);

        var reviewed = review(ReviewDecision.CHECK);

        assertThat(reviewed.observed()).isEqualTo(Observed.SUCCESS);
        assertThat(subject.status).isEqualTo(PayoutStatus.PAID_OUT);
        verify(store).saveReviewed(any(), any());
        verify(store).release(subject);
        nothingSent();
    }

    @Test
    void neverSentOnlyAllowsARestart() {
        when(rules.judge(any(), eq(true), eq(false), any())).thenReturn(Observed.ABSENT);

        review(ReviewDecision.NOT_SENT);

        assertThat(subject.status).isEqualTo(PayoutStatus.BLOCKED);
        assertThat(subject.blockedReason).isEqualTo(BlockedReason.TRANSFER_REFUSED);
        assertThat(attempt.status).isEqualTo(PayoutAttempt.Status.FAILED);
        nothingSent();
    }

    @Test
    void aRefusedDecisionSavesNothingAndFreesTheRow() {
        when(rules.judge(any(), anyBoolean(), anyBoolean(), any()))
                .thenThrow(new ReviewRejectedException(ReviewRejectedException.Reason.PROVIDER_UNAVAILABLE));

        assertThat(catchThrowableOfType(ReviewRejectedException.class, () -> review(ReviewDecision.NOT_SENT)))
                .isNotNull();

        verify(store, never()).saveReviewed(any(), any());
        verify(store).release(subject);
    }

    @Test
    void aBusyOrSettledTransferIsNotReviewed() {
        when(store.claim(any(), any(), any())).thenReturn(Optional.empty());
        assertThat(catchThrowableOfType(ReviewRejectedException.class, () -> review(ReviewDecision.CHECK))
                        .reason())
                .isEqualTo(ReviewRejectedException.Reason.BUSY);

        subject.blockedReason = BlockedReason.TRANSFER_REFUSED;
        assertThat(catchThrowableOfType(ReviewRejectedException.class, () -> review(ReviewDecision.CHECK))
                        .reason())
                .isEqualTo(ReviewRejectedException.Reason.NOT_IN_REVIEW);
    }

    @Test
    void aRestartFirstLooksForTheDeclaredTransfer() {
        restarted();
        found(OperationStatus.SUCCESS);

        service.processDue();

        assertThat(subject.status).isEqualTo(PayoutStatus.PAID_OUT);
        assertThat(subject.attempt).isSameAs(attempt);
        assertThat(attempt.status).isEqualTo(PayoutAttempt.Status.SUCCEEDED);
        nothingSent();
    }

    @Test
    void aRestartWaitsWhileTheDeclaredTransferIsUnreadable() {
        restarted();
        JekoException unreadable = mock();
        when(jeko.findTransfer(any(), any(), any())).thenThrow(unreadable);

        service.processDue();

        assertThat(subject.status).isEqualTo(PayoutStatus.PENDING);
        assertThat(subject.nextAttemptAt).isEqualTo(NOW.plus(Duration.ofMinutes(1)));
        nothingSent();
    }

    @Test
    void aRestartSendsANewAttemptWhenTheDeclaredOneIsStillAbsentOrFailed() {
        restarted();
        found(OperationStatus.ERROR);
        when(jeko.createTransfer(any(), any()))
                .thenReturn(new Transfer("wth-2", null, OperationStatus.PENDING, new Money(10_000, "XOF"), null));

        service.processDue();

        assertThat(subject.status).isEqualTo(PayoutStatus.SUBMITTED);
        assertThat(subject.attempt.reference).isNotEqualTo(REFERENCE);
        assertThat(subject.attempt.lastSentAt).isEqualTo(NOW);
    }

    @Test
    void aLateTransferIsAttachedWhenNothingElseLeft() {
        restarted();
        found(OperationStatus.SUCCESS);

        assertThat(service.notified(SHOP, REFERENCE, "txn-1")).isTrue();

        assertThat(subject.status).isEqualTo(PayoutStatus.PAID_OUT);
        verify(store).reattach(subject, null);
        verify(reviews, never()).contradicted(any(), any(), any());
    }

    @Test
    void aLateTransferAfterANewOneRaisesTheAlert() {
        restarted();
        subject.attempt = new PayoutAttempt(2, "nouvel-essai", "contact-1", 10_000, NOW);
        subject.attempt.maybeSent = true;
        subject.status = PayoutStatus.SUBMITTED;
        found(OperationStatus.PENDING);
        assertThat(service.notified(SHOP, REFERENCE, "txn-1")).isFalse();
        verify(reviews, never()).contradicted(any(), any(), any());

        subject.attempt = new PayoutAttempt(2, "nouvel-essai", "contact-1", 10_000, NOW);
        subject.attempt.maybeSent = true;
        found(OperationStatus.SUCCESS);
        assertThat(service.notified(SHOP, REFERENCE, "txn-1")).isTrue();

        verify(reviews).contradicted(TransferKind.PAYOUT, ID, REFERENCE);
        assertThat(subject.status).isEqualTo(PayoutStatus.SUBMITTED);
    }

    /** Déclaré jamais parti, puis relancé. */
    private void restarted() {
        attempt.status = PayoutAttempt.Status.FAILED;
        subject.attempt = null;
        when(store.failedAttempt(SHOP, ID, REFERENCE)).thenReturn(Optional.of(attempt));
        subject.status = PayoutStatus.PENDING;
        subject.blockedReason = null;
        when(store.findNotified(SHOP, REFERENCE, "txn-1")).thenReturn(Optional.of(ID));
        when(reviews.referencesDeclaredNotSent(TransferKind.PAYOUT, SHOP, ID)).thenReturn(List.of(REFERENCE));
        when(reviews.declaredNotSent(TransferKind.PAYOUT, SHOP, REFERENCE)).thenReturn(Optional.of(ID));
    }

    private void found(OperationStatus status) {
        when(jeko.findTransfer(any(), any(), any()))
                .thenReturn(Optional.of(new Transaction("txn-1", status, new Money(10_000, "XOF"), null, null)));
    }

    private Payouts.Reviewed review(ReviewDecision decision) {
        return service.review(SHOP, ID, new ReviewRequest(decision, null, "Vu avec Jèko"), REVIEWER);
    }

    private void nothingSent() {
        verify(jeko, never()).createTransfer(any(), any());
    }
}
