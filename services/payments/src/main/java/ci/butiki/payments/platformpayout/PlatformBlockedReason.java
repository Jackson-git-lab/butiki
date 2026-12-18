package ci.butiki.payments.platformpayout;

/** Pourquoi un virement attend l'équipe. */
enum PlatformBlockedReason {
    COMPLIANCE_REQUIRED,
    INSUFFICIENT_BALANCE,
    /** Autre refus de Jèko, par exemple un numéro invalide. */
    TRANSFER_REFUSED,
    FAILED_TOO_OFTEN,
    /** Sort du transfert incertain : à vérifier par l'équipe. */
    REVIEW_REQUIRED
}
