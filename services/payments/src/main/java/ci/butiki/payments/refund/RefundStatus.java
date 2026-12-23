package ci.butiki.payments.refund;

/** États d'un remboursement. */
public enum RefundStatus {
    /** Transfert à envoyer. */
    PENDING,
    /** Ordre en cours d'envoi à Jèko. */
    SUBMITTING,
    /** Accepté par Jèko, pas encore terminé. */
    SUBMITTED,
    /** Envoyé peut-être : on ne sait pas si Jèko l'a reçu. */
    UNKNOWN,
    COMPLETED,
    /** Impossible tel quel : attend le commerçant, qui relance quand c'est permis, ou l'équipe. */
    BLOCKED,
    /** Remboursement fait par le commerçant lui-même, déclaré. */
    DECLARED
}
