package ci.butiki.payments.payout;

import java.time.Instant;
import java.util.UUID;

/** Ligne de {@code payments.payouts}, avec son essai encore ouvert. */
class Payout {

    final UUID shopId;
    final UUID id;
    /** Numéro de prise en charge : une écriture faite avec un numéro dépassé est refusée. */
    final long version;

    UUID paymentId;
    UUID orderId;
    String orderNumber;
    long amount;
    String currency;
    PayoutStatus status;
    BlockedReason blockedReason;
    int attemptCount;
    /** Transferts échoués depuis la dernière relance du commerçant. */
    int failureCount;

    int checkCount;
    Instant nextAttemptAt;
    Long providerFeeAmount;
    Instant paidAt;
    Instant createdAt;
    /** Dernier essai tant qu'il n'est pas connu comme échoué. */
    PayoutAttempt attempt;

    Payout(UUID shopId, UUID id, long version) {
        this.shopId = shopId;
        this.id = id;
        this.version = version;
    }

    @Override
    public String toString() {
        return "Payout[shopId=" + shopId + ", id=" + id + ", status=" + status + "]";
    }
}
