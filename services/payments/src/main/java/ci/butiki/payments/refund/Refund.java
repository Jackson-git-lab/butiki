package ci.butiki.payments.refund;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Ligne de {@code payments.refunds}. */
class Refund {

    final UUID shopId;
    final UUID id;
    /** Numéro de prise en charge : une écriture faite avec un numéro dépassé est refusée. */
    final long version;

    UUID paymentId;
    UUID orderId;
    String orderNumber;
    long amount;
    String currency;
    RefundMode mode;
    RefundCause cause;
    RefundStatus status;
    RefundBlockedReason blockedReason;
    LocalDate declaredOn;
    /** Repère du transfert ouvert chez Jèko ; {@code null} tant qu'aucun essai n'est ouvert. */
    String reference;

    String contactId;
    /** Faux seulement si Jèko n'a sûrement rien reçu. */
    boolean maybeSent;

    String providerTransferId;
    Long providerFeeAmount;
    int attemptCount;
    /** Transferts échoués depuis la dernière relance du commerçant. */
    int failureCount;

    int checkCount;
    Instant nextAttemptAt;
    Instant completedAt;
    Instant createdAt;
    /** Début de l'essai ouvert. */
    Instant attemptStartedAt;
    /** Dernier envoi de l'essai ouvert, renvois compris ; {@code null} s'il n'a pas été noté. */
    Instant lastSentAt;

    Refund(UUID shopId, UUID id, long version) {
        this.shopId = shopId;
        this.id = id;
        this.version = version;
    }

    @Override
    public String toString() {
        return "Refund[shopId=" + shopId + ", id=" + id + ", status=" + status + "]";
    }
}
