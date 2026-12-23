package ci.butiki.payments.payment;

/** États d'un essai de paiement. */
public enum PaymentStatus {
    /** Demande pas encore confirmée par Jèko. */
    CREATED,
    /** Page de paiement ouverte. */
    REQUESTED,
    SUCCEEDED,
    FAILED,
    /** Échéance passée sans résultat ; relu encore quelque temps, un paiement tardif reste possible. */
    EXPIRED,
    REQUEST_FAILED,
    AMOUNT_MISMATCH,
    ABANDONED;

    boolean active() {
        return this == CREATED || this == REQUESTED;
    }

    /** La page de paiement a été ouverte et aucun résultat n'est connu. */
    boolean awaitsResult() {
        return this == REQUESTED || this == EXPIRED;
    }

    /** Sans argent reçu ni page de paiement ouverte : un nouvel essai ne peut pas faire payer deux fois. */
    boolean allowsNewAttempt() {
        return this == FAILED || this == REQUEST_FAILED;
    }
}
