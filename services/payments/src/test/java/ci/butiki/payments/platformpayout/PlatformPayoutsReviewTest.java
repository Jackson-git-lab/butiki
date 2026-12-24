package ci.butiki.payments.platformpayout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ci.butiki.payments.account.PlatformAccounts;
import ci.butiki.payments.jeko.ApiCredentials;
import ci.butiki.payments.jeko.JekoException;
import ci.butiki.payments.jeko.JekoMerchant;
import ci.butiki.payments.jeko.MerchantKey;
import ci.butiki.payments.jeko.Money;
import ci.butiki.payments.jeko.OperationStatus;
import ci.butiki.payments.jeko.Transaction;
import ci.butiki.payments.jeko.Transfer;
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
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Règles d'argent du virement vers Butiki au sort incertain, sans base : jamais deux transferts pour la même somme. */
class PlatformPayoutsReviewTest {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

    private static final UUID ID = UUID.randomUUID();
    private static final String REFERENCE = "ancien-essai";
    private static final MerchantKey KEY = new MerchantKey(new ApiCredentials("id", "cle"), "magasin");
    private static final Reviewer REVIEWER = new Reviewer(UUID.randomUUID(), null);

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final PlatformPayoutStore store = mock();
    private final JekoMerchant jeko = mock();
    private final TransferReviews reviews = mock();
    private final ReviewRules rules = mock();
    private final PlatformAccounts accounts = mock();
    private final PlatformContacts contacts = mock();

    private PlatformPayouts service;
    private PlatformPayout subject;
    private PlatformPayoutAttempt attempt;

    @BeforeEach
    void inReview() {
        service = new PlatformPayouts(
                store,
                accounts,
                contacts,
                jeko,
                reviews,
                rules,
                new PlatformPayoutProperties(
                        LocalTime.of(1, 0),
                        2_000_000,
                        Duration.ofHours(24),
                        Duration.ofMinutes(5),
                        Map.of(),
                        List.of(Duration.ofMinutes(1)),
                        List.of(Duration.ofMinutes(1)),
                        Duration.ofMinutes(30),
                        Duration.ofMinutes(30),
                        Duration.ofMinutes(5)),
                clock);
        when(accounts.find("SN")).thenReturn(Optional.of(new PlatformAccounts.Platform("SN", "XOF", KEY, 150, 150)));
        when(contacts.resolve("SN")).thenReturn(new PlatformContacts.Ready("contact-1"));
        subject = new PlatformPayout(ID, 1);
        subject.country = "SN";
        subject.amount = 10_000;
        subject.currency = "XOF";
        subject.status = PlatformPayoutStatus.BLOCKED;
        subject.blockedReason = PlatformBlockedReason.REVIEW_REQUIRED;
        subject.attemptCount = 1;
        attempt = new PlatformPayoutAttempt(1, REFERENCE, "contact-1", 10_000, NOW.minus(Duration.ofDays(2)));
        attempt.maybeSent = true;
        subject.attempt = attempt;
        when(store.find(ID)).thenReturn(Optional.of(subject));
        when(store.claim(any(), any())).thenReturn(Optional.of(subject));
        when(store.claimDue(any())).thenReturn(Optional.of(subject));
        when(jeko.findTransfer(any(), any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void aCheckAppliesWhatJekoAnswers() {
        found(OperationStatus.SUCCESS);
        when(rules.judge(any(), eq(true), eq(false), any())).thenReturn(Observed.SUCCESS);

        var reviewed = review(ReviewDecision.CHECK);

        assertThat(reviewed.observed()).isEqualTo(Observed.SUCCESS);
        assertThat(subject.status).isEqualTo(PlatformPayoutStatus.PAID_OUT);
        verify(store).saveReviewed(any(), any());
        verify(store).release(subject);
        nothingSent();
    }

    @Test
    void neverSentOnlyAllowsARestart() {
        when(rules.judge(any(), eq(true), eq(false), any())).thenReturn(Observed.ABSENT);

        review(ReviewDecision.NOT_SENT);

        assertThat(subject.status).isEqualTo(PlatformPayoutStatus.BLOCKED);
        assertThat(subject.blockedReason).isEqualTo(PlatformBlockedReason.TRANSFER_REFUSED);
        assertThat(attempt.status).isEqualTo(PlatformPayoutAttempt.Status.FAILED);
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
        when(store.claim(any(), any())).thenReturn(Optional.empty());
        assertThat(catchThrowableOfType(ReviewRejectedException.class, () -> review(ReviewDecision.CHECK))
                        .reason())
                .isEqualTo(ReviewRejectedException.Reason.BUSY);

        subject.blockedReason = PlatformBlockedReason.TRANSFER_REFUSED;
        assertThat(catchThrowableOfType(ReviewRejectedException.class, () -> review(ReviewDecision.CHECK))
                        .reason())
                .isEqualTo(ReviewRejectedException.Reason.NOT_IN_REVIEW);
    }

    @Test
    void aRestartFirstLooksForTheDeclaredTransfer() {
        restarted();
        found(OperationStatus.SUCCESS);

        service.processDue();

        assertThat(subject.status).isEqualTo(PlatformPayoutStatus.PAID_OUT);
        assertThat(subject.attempt).isSameAs(attempt);
        assertThat(attempt.status).isEqualTo(PlatformPayoutAttempt.Status.SUCCEEDED);
        nothingSent();
    }

    @Test
    void aRestartWaitsWhileTheDeclaredTransferIsUnreadable() {
        restarted();
        JekoException unreadable = mock();
        when(jeko.findTransfer(any(), any(), any())).thenThrow(unreadable);

        service.processDue();

        assertThat(subject.status).isEqualTo(PlatformPayoutStatus.PENDING);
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

        assertThat(subject.status).isEqualTo(PlatformPayoutStatus.SUBMITTED);
        assertThat(subject.attempt.reference).isNotEqualTo(REFERENCE);
        assertThat(subject.attempt.lastSentAt).isEqualTo(NOW);
    }

    @Test
    void aLateTransferIsAttachedWhenNothingElseLeft() {
        restarted();
        found(OperationStatus.SUCCESS);

        assertThat(service.notified(REFERENCE)).isTrue();

        assertThat(subject.status).isEqualTo(PlatformPayoutStatus.PAID_OUT);
        verify(store).reattach(subject, null);
        verify(reviews, never()).contradicted(any(), any(), any());
    }

    @Test
    void aLateTransferAfterANewOneRaisesTheAlert() {
        restarted();
        subject.attempt = new PlatformPayoutAttempt(2, "nouvel-essai", "contact-1", 10_000, NOW);
        subject.attempt.maybeSent = true;
        subject.status = PlatformPayoutStatus.SUBMITTED;
        found(OperationStatus.PENDING);
        assertThat(service.notified(REFERENCE)).isFalse();
        verify(reviews, never()).contradicted(any(), any(), any());

        subject.attempt = new PlatformPayoutAttempt(2, "nouvel-essai", "contact-1", 10_000, NOW);
        subject.attempt.maybeSent = true;
        found(OperationStatus.SUCCESS);
        assertThat(service.notified(REFERENCE)).isTrue();

        verify(reviews).contradicted(TransferKind.PLATFORM_PAYOUT, ID, REFERENCE);
        assertThat(subject.status).isEqualTo(PlatformPayoutStatus.SUBMITTED);
    }

    /** Déclaré jamais parti, puis relancé. */
    private void restarted() {
        attempt.status = PlatformPayoutAttempt.Status.FAILED;
        subject.attempt = null;
        when(store.failedAttempt(ID, REFERENCE)).thenReturn(Optional.of(attempt));
        subject.status = PlatformPayoutStatus.PENDING;
        subject.blockedReason = null;
        when(store.findNotified(REFERENCE)).thenReturn(Optional.of(ID));
        when(reviews.referencesDeclaredNotSent(TransferKind.PLATFORM_PAYOUT, null, ID))
                .thenReturn(List.of(REFERENCE));
        when(reviews.declaredNotSent(TransferKind.PLATFORM_PAYOUT, null, REFERENCE))
                .thenReturn(Optional.of(ID));
    }

    private void found(OperationStatus status) {
        when(jeko.findTransfer(any(), any(), any()))
                .thenReturn(Optional.of(new Transaction("txn-1", status, new Money(10_000, "XOF"), null, null)));
    }

    private PlatformPayouts.Reviewed review(ReviewDecision decision) {
        return service.review(ID, new ReviewRequest(decision, null, "Vu avec Jèko"), REVIEWER);
    }

    private void nothingSent() {
        verify(jeko, never()).createTransfer(any(), any());
    }
}
