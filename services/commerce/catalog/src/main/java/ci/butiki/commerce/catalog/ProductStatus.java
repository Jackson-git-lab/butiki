package ci.butiki.commerce.catalog;

public enum ProductStatus {
    /** En préparation : invisible dans la vitrine. */
    DRAFT,
    /** En vente. */
    ACTIVE,
    /** Retiré de la vente, gardé pour l'historique des commandes. */
    ARCHIVED
}
