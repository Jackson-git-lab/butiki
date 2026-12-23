package ci.butiki.payments.platformpayout;

/** États d'un virement quotidien, comme ceux d'un reversement sans retenue ni annulation. */
public enum PlatformPayoutStatus {
    /** À envoyer. */
    PENDING,
    /** Ordre en cours d'envoi à Jèko. */
    SUBMITTING,
    /** Accepté par Jèko, pas encore terminé. */
    SUBMITTED,
    /** Envoyé peut-être : on ne sait pas si Jèko l'a reçu. */
    UNKNOWN,
    PAID_OUT,
    /** Refusé ou incertain : attend l'équipe. */
    BLOCKED
}
