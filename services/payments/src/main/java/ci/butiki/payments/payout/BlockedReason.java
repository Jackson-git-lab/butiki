package ci.butiki.payments.payout;

/** Pourquoi un reversement attend une action. */
public enum BlockedReason {
    ACCOUNT_NOT_READY,
    COMPLIANCE_REQUIRED,
    INSUFFICIENT_BALANCE,
    /** Autre refus de Jèko, par exemple un numéro invalide. */
    TRANSFER_REFUSED,
    FAILED_TOO_OFTEN,
    /** Sort du transfert incertain : à vérifier par l'équipe, sans relance possible du commerçant. */
    REVIEW_REQUIRED
}
