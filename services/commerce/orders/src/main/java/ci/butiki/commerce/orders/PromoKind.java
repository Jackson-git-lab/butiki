package ci.butiki.commerce.orders;

/** Nature de la remise d'un code promo. */
public enum PromoKind {
    /** Pourcentage du sous-total, arrondi vers le bas, avec un plafond facultatif. */
    PERCENT,
    /** Montant fixe, jamais supérieur au sous-total. */
    FIXED
}
