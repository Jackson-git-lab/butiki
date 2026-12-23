package ci.butiki.payments.refund;

/** Pourquoi un remboursement par transfert attend une action. */
public enum RefundBlockedReason {
    /** Numéro du payeur absent ou effacé : le client doit être remboursé autrement, par le commerçant. */
    PAYER_NUMBER_UNAVAILABLE,
    /** Le reversement est déjà parti ou peut l'être : l'argent n'est plus dans le magasin. */
    PAYOUT_ALREADY_SENT,
    ACCOUNT_NOT_READY,
    INSUFFICIENT_BALANCE,
    /** Autre refus de Jèko. */
    TRANSFER_REFUSED,
    FAILED_TOO_OFTEN,
    /** Sort du transfert incertain : à vérifier par l'équipe, sans relance possible. */
    REVIEW_REQUIRED;

    /** Le commerçant peut relancer : aucun transfert n'est peut-être parti, et la cause se corrige. */
    boolean retryable() {
        return this == ACCOUNT_NOT_READY
                || this == INSUFFICIENT_BALANCE
                || this == TRANSFER_REFUSED
                || this == FAILED_TOO_OFTEN;
    }
}
