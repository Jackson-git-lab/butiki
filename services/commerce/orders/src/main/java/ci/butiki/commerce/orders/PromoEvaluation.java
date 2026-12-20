package ci.butiki.commerce.orders;

/**
 * Résultat de l'examen d'un code promo pour un panier : soit une remise (éventuellement nulle), soit le motif du
 * refus. Sans code saisi, c'est {@link #none()}.
 *
 * @param code code retrouvé ; null sans code ou pour un code inconnu
 */
record PromoEvaluation(PromoCode code, long discountAmount, PromoProblem problem) {

    private static final PromoEvaluation NONE = new PromoEvaluation(null, 0, null);

    static PromoEvaluation none() {
        return NONE;
    }

    static PromoEvaluation applied(PromoCode code, long discountAmount) {
        return new PromoEvaluation(code, discountAmount, null);
    }

    static PromoEvaluation rejected(PromoProblem problem) {
        return new PromoEvaluation(null, 0, problem);
    }

    /** Le code est accepté et la remise s'applique. */
    boolean isApplied() {
        return code != null && problem == null;
    }

    boolean isRejected() {
        return problem != null;
    }
}
