package ci.butiki.commerce.orders;

/** Qui a changé le statut d'une commande. */
public enum Actor {
    CUSTOMER,
    MERCHANT,
    /** Un traitement automatique : confirmation de paiement, expiration, stock insuffisant. */
    SYSTEM
}
