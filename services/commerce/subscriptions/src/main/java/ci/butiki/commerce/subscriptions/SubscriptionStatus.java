package ci.butiki.commerce.subscriptions;

/** État d'un abonnement ; les transitions sont dans {@link Lifecycle}. */
public enum SubscriptionStatus {
    /** Essai gratuit : la boutique se prépare mais ne se publie pas. */
    TRIALING,
    /** Essai fini sans paiement. */
    TRIAL_ENDED,
    /** Période payée en cours. */
    ACTIVE,
    /** Échéance passée sans paiement : la boutique reste en ligne pendant la grâce. */
    PAST_DUE,
    /** Grâce finie : la boutique est en pause, sans perte de données. */
    PAUSED,
    /** Boutique fermée : plus de tâche ni de lien. */
    CLOSED;

    /** La boutique peut être mise en ligne. */
    public boolean allowsPublication() {
        return this == ACTIVE || this == PAST_DUE;
    }

    /** L'offre payée s'applique (plafonds de l'offre, pas ceux de l'essai). */
    public boolean hasPaidPlan() {
        return this == ACTIVE || this == PAST_DUE || this == PAUSED;
    }
}
