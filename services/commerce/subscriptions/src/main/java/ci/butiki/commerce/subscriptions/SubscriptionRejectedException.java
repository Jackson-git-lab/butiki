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
        CLOSED,
        /** Paiement en ligne impossible : pas de prix dans la devise de la boutique, ni de compte de paiement du pays. */
        PAYMENT_UNAVAILABLE,
        /** Rien à payer pour le moment : période déjà payée d'avance, ou couverte par un mois en crédit. */
        NOT_DUE,
        /** Le montant affiché n'est plus celui de l'échéance. */
        AMOUNT_CHANGED,
        /** Offre ou montant attendu absent, ou offre qui n'est pas celle de la boutique. */
        CHECKOUT_INVALID,
        /** Aucune échéance n'a encore été ouverte. */
        NO_CHECKOUT,
        /** Facture inconnue pour cette boutique. */
        INVOICE_NOT_FOUND,
        /** Facture émise dont le PDF n'est pas encore rangé : réessayer dans quelques minutes. */
        INVOICE_PENDING,
        /** Changement d'offre refusé : devise, montant, date ou motif invalide. */
        INVALID_PLAN_CHANGE,
        /** Offre inconnue. */
        PLAN_NOT_FOUND,
        /** Nouveau prix annoncé moins de 30 jours à l'avance. */
        PRICE_NOTICE,
        /** Un prix existe déjà à cette date dans cette devise. */
        PRICE_EXISTS,
        /** Une offre sans prix en vigueur ne peut pas être proposée. */
        PLAN_WITHOUT_PRICE,
        /** L'offre appliquée à l'ouverture des boutiques reste proposée. */
        DEFAULT_PLAN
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
