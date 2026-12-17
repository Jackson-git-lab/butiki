package ci.butiki.commerce.subscriptions;

/** Demande refusée, avec un code stable pour l'API (voir {@link SubscriptionErrors}). */
public class SubscriptionRejectedException extends RuntimeException {

    public enum Reason {
        /** La boutique n'a pas d'abonnement. */
        NOT_FOUND,
        /** Pays inconnu pour la liste des offres. */
        INVALID_COUNTRY,
        /** Période hors ligne refusée : montant ou note invalide. */
        INVALID_MANUAL_PERIOD,
        /** Boutique fermée : plus aucune période ne s'enregistre. */
        CLOSED
    }

    private final Reason reason;

    public SubscriptionRejectedException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
