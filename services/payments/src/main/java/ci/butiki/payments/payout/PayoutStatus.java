package ci.butiki.payments.payout;

/** États d'un reversement. */
public enum PayoutStatus {
    /** À envoyer. */
    PENDING,
    /** Ordre en cours d'envoi à Jèko. */
    SUBMITTING,
    /** Accepté par Jèko, pas encore terminé. */
    SUBMITTED,
    /** Envoyé peut-être : on ne sait pas si Jèko l'a reçu. */
    UNKNOWN,
    PAID_OUT,
    /** Refusé ou incertain : attend le commerçant, qui relance, ou l'équipe. */
    BLOCKED,
    /** Numéro de reversement changé récemment : attend la fin de la suspension. */
    HOLD,
    /** Commande annulée avant l'envoi. */
    CANCELLED
}
