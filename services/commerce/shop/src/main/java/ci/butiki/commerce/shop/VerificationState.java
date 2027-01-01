package ci.butiki.commerce.shop;

/** Où en est la vérification du vendeur d'une boutique. Le badge n'existe que pour {@link #VERIFIED}. */
enum VerificationState {
    NOT_VERIFIED,
    PENDING,
    VERIFIED,
    /** Le nom du vendeur a changé depuis la vérification : l'équipe doit le confirmer. */
    NAME_TO_REVIEW,
    /** Badge retiré par l'équipe. */
    WITHDRAWN,
    /** Paiement en ligne suspendu. */
    SUSPENDED
}
