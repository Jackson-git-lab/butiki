package ci.butiki.payments.refund;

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
import ci.butiki.payments.review.Observed;
import ci.butiki.payments.review.ReviewDecision;
import ci.butiki.payments.review.ReviewRejectedException;
import ci.butiki.payments.review.ReviewRequest;
import ci.butiki.payments.review.ReviewRules;
import ci.butiki.payments.review.Reviewer;
import ci.butiki.payments.review.TransferKind;
import ci.butiki.payments.review.TransferReviews;
import ci.butiki.payments.secrets.EncryptedSecret;
import ci.butiki.payments.secrets.SecretCipher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Règles d'argent du remboursement au sort incertain, sans base : jamais deux transferts pour la même somme. */
class RefundsReviewTest {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");
    private static final UUID SHOP = UUID.randomUUID();
    private static final UUID ID = UUID.randomUUID();
    private static final String REFERENCE = "ancien-essai";
    private static final MerchantKey KEY = new MerchantKey(new ApiCredentials("id", "cle"), "magasin");
    private static final Reviewer REVIEWER = new Reviewer(UUID.randomUUID(), null);

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final RefundStore store = mock();
    private final JekoMerchant jeko = mock();
    private final TransferReviews reviews = mock();
    private final ReviewRules rules = mock();
    private final MerchantKeys merchants = mock();
    private final SecretCipher cipher = mock();

    private Refunds service;
    private Refund subject;

    @BeforeEach
    void inReview() {
        service = new Refunds(
                store,
                jeko,
                merchants,
                cipher,
                reviews,
                rules,
                new RefundProperties(
                        List.of(Duration.ofMinutes(1)),
                        List.of(Duration.ofMinutes(1)),
                        Duration.ofMinutes(30),
                        Duration.ofMinutes(30),
                        Duration.ofMinutes(5)),
                clock);
        when(merchants.find(SHOP))
                .thenReturn(Optional.of(new MerchantKeys.Merchant("CI", true, KEY, "contact-1", null)));
        when(store.payerNumber(any(), any())).thenReturn(Optional.of(new EncryptedSecret(new byte[] {1}, 1)));
        when(cipher.decrypt(any(), any(), any())).thenReturn("+2250700000099");
        subject = new Refund(SHOP, ID, 1);
        subject.paymentId = UUID.randomUUID();
        subject.orderNumber = "CA-0001";
        subject.mode = RefundMode.TRANSFER_FROM_STORE;
        subject.contactId = "contact-1";
        subject.createdAt = NOW.minus(Duration.ofDays(2));
        subject.amount = 10_000;
        subject.currency = "XOF";
        subject.status = RefundStatus.BLOCKED;
        subject.blockedReason = RefundBlockedReason.REVIEW_REQUIRED;
        subject.attemptCount = 1;
        subject.reference = REFERENCE;
        subject.maybeSent = true;
        subject.attemptStartedAt = NOW.minus(Duration.ofDays(2));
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
        assertThat(subject.status).isEqualTo(RefundStatus.COMPLETED);
        verify(store).saveReviewed(any(), any());
        verify(store).release(subject);
        nothingSent();
    }

    @Test
    void neverSentOnlyAllowsARestart() {
        when(rules.judge(any(), eq(true), eq(false), any())).thenReturn(Observed.ABSENT);

        review(ReviewDecision.NOT_SENT);

        assertThat(subject.status).isEqualTo(RefundStatus.BLOCKED);
        assertThat(subject.blockedReason).isEqualTo(RefundBlockedReason.TRANSFER_REFUSED);
        assertThat(subject.reference).isNull();
        assertThat(subject.maybeSent).isFalse();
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

        subject.blockedReason = RefundBlockedReason.TRANSFER_REFUSED;
        assertThat(catchThrowableOfType(ReviewRejectedException.class, () -> review(ReviewDecision.CHECK))
                        .reason())
                .isEqualTo(ReviewRejectedException.Reason.NOT_IN_REVIEW);
    }

    @Test
    void aRestartFirstLooksForTheDeclaredTransfer() {
        restarted();
        found(OperationStatus.SUCCESS);

        service.processDue();

        assertThat(subject.status).isEqualTo(RefundStatus.COMPLETED);
        assertThat(subject.reference).isEqualTo(REFERENCE);
        nothingSent();
    }

    @Test
    void aRestartWaitsWhileTheDeclaredTransferIsUnreadable() {
        restarted();
        JekoException unreadable = mock();
        when(jeko.findTransfer(any(), any(), any())).thenThrow(unreadable);

        service.processDue();

        assertThat(subject.status).isEqualTo(RefundStatus.PENDING);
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

        assertThat(subject.status).isEqualTo(RefundStatus.SUBMITTED);
        assertThat(subject.reference).isNotEqualTo(REFERENCE);
        assertThat(subject.lastSentAt).isEqualTo(NOW);
    }

    @Test
    void aLateTransferIsAttachedWhenNothingElseLeft() {
        restarted();
        found(OperationStatus.SUCCESS);

        assertThat(service.notified(SHOP, REFERENCE, "txn-1")).isTrue();

        assertThat(subject.status).isEqualTo(RefundStatus.COMPLETED);
        verify(store).save(subject);
        verify(reviews, never()).contradicted(any(), any(), any());
    }

    @Test
    void aLateTransferAfterANewOneRaisesTheAlert() {
        restarted();
        subject.reference = "nouvel-essai";
        subject.maybeSent = true;
        subject.status = RefundStatus.SUBMITTED;
        found(OperationStatus.PENDING);
        assertThat(service.notified(SHOP, REFERENCE, "txn-1")).isFalse();
        verify(reviews, never()).contradicted(any(), any(), any());

        subject.reference = "nouvel-essai";
        subject.maybeSent = true;
        found(OperationStatus.SUCCESS);
        assertThat(service.notified(SHOP, REFERENCE, "txn-1")).isTrue();

        verify(reviews).contradicted(TransferKind.REFUND, ID, REFERENCE);
        assertThat(subject.status).isEqualTo(RefundStatus.SUBMITTED);
    }

    /** Déclaré jamais parti, puis relancé. */
    private void restarted() {
        subject.reference = null;
        subject.maybeSent = false;
        subject.status = RefundStatus.PENDING;
        subject.blockedReason = null;
        when(store.findNotified(SHOP, REFERENCE, "txn-1")).thenReturn(Optional.empty());
        when(reviews.referencesDeclaredNotSent(TransferKind.REFUND, SHOP, ID)).thenReturn(List.of(REFERENCE));
        when(reviews.declaredNotSent(TransferKind.REFUND, SHOP, REFERENCE)).thenReturn(Optional.of(ID));
    }

    private void found(OperationStatus status) {
        when(jeko.findTransfer(any(), any(), any()))
                .thenReturn(Optional.of(new Transaction("txn-1", status, new Money(10_000, "XOF"), null, null)));
    }

    private Refunds.Reviewed review(ReviewDecision decision) {
        return service.review(SHOP, ID, new ReviewRequest(decision, null, "Vu avec Jèko"), REVIEWER);
    }

    private void nothingSent() {
        verify(jeko, never()).createTransfer(any(), any());
    }
}
