package ci.butiki.payments.platformpayout;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Ligne de {@code payments.platform_payouts}, avec son essai encore ouvert. */
class PlatformPayout {

    final UUID id;
    /** Numéro de prise en charge : une écriture faite avec un numéro dépassé est refusée. */
    final long version;

    String country;
    LocalDate businessDay;
    int chunk;
    long amount;
    String currency;
    PlatformPayoutStatus status;
    PlatformBlockedReason blockedReason;
    int attemptCount;
    /** Transferts échoués. */
    int failureCount;

    int checkCount;
    Instant nextAttemptAt;
    Long providerFeeAmount;
    Instant paidAt;
    /** Dernier essai tant qu'il n'est pas connu comme échoué. */
    PlatformPayoutAttempt attempt;

    PlatformPayout(UUID id, long version) {
        this.id = id;
        this.version = version;
    }

    @Override
    public String toString() {
        return "PlatformPayout[id=" + id + ", country=" + country + ", day=" + businessDay + ", chunk=" + chunk
                + ", status=" + status + "]";
    }
}
