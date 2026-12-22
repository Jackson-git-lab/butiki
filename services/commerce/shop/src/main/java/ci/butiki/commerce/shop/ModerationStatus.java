package ci.butiki.commerce.shop;

/** Décision de la plateforme sur une boutique, indépendante de son statut de publication. */
public enum ModerationStatus {
    ACTIVE,
    /** Vitrine, panier et commandes fermés, levable par un administrateur. */
    SUSPENDED,
    /** Même effet que la suspension, mais décidée comme définitive : seul un administrateur peut la lever. */
    BANNED
}
