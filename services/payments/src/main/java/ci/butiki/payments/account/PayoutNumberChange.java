package ci.butiki.payments.account;

import ci.butiki.payments.secrets.EncryptedSecret;
import java.time.Instant;
import java.util.UUID;

/** Ligne de {@code payments.payout_number_changes}. */
record PayoutNumberChange(
        UUID shopId,
        UUID id,
        EncryptedSecret newNumber,
        String newNumberHash,
        String newNumberMasked,
        Status status,
        UUID actor,
        Instant effectiveAt,
        String cancelTokenHash) {

    enum Status {
        AWAITING_CODE,
        CONFIRMED,
        CANCELLED,
        APPLIED
    }
}
