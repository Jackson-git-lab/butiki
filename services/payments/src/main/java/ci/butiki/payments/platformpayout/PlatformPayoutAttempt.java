package ci.butiki.payments.platformpayout;

import java.time.Instant;
import java.util.UUID;

/**
 * Ligne de {@code payments.platform_payout_attempts}. Référence, destinataire et montant ne changent plus : un renvoi
 * répète exactement la même demande.
 */
class PlatformPayoutAttempt {

    enum Status {
        OPEN,
        SUCCEEDED,
        FAILED
    }

    final int number;
    final String reference;
    final String contactId;
    final long amount;
    final Instant createdAt;

    Status status = Status.OPEN;
    /** Faux seulement si Jèko n'a sûrement rien reçu. */
    boolean maybeSent;
    /** Dernier envoi, renvois compris ; {@code null} pour un essai jamais envoyé ou antérieur à cette donnée. */
    Instant lastSentAt;

    String providerTransferId;
    String errorCode;

    PlatformPayoutAttempt(int number, String reference, String contactId, long amount, Instant createdAt) {
        this.number = number;
        this.reference = reference;
        this.contactId = contactId;
        this.amount = amount;
        this.createdAt = createdAt;
    }

    static PlatformPayoutAttempt next(int number, String contactId, long amount, Instant now) {
        return new PlatformPayoutAttempt(
                number, "B" + UUID.randomUUID().toString().replace("-", ""), contactId, amount, now);
    }
}
