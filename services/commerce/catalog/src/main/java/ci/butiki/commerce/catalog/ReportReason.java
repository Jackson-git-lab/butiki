package ci.butiki.commerce.catalog;

public enum ReportReason {
    /** Produit interdit à la vente. */
    PROHIBITED,
    COUNTERFEIT,
    /** Arnaque ou tromperie. */
    FRAUD,
    DANGEROUS,
    /** Contenu choquant. */
    OFFENSIVE,
    OTHER
}
