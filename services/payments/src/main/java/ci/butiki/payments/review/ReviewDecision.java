package ci.butiki.payments.review;

/** Ce que l'équipe peut décider d'un transfert au sort incertain. Aucune ne fait partir d'argent. */
public enum ReviewDecision {
    /** Relire Jèko et appliquer ce qu'il répond. */
    CHECK,
    /** Constater que le transfert n'est jamais parti : refusé si Jèko le connaît. */
    NOT_SENT
}
