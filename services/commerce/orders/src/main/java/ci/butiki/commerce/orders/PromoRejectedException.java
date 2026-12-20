package ci.butiki.commerce.orders;

/**
 * Code promo refusé au moment de prendre son utilisation, dans la transaction de la commande : elle est annulée avec
 * lui. Vue par le client comme {@code promo.rejected} (voir {@link CheckoutErrors}).
 */
class PromoRejectedException extends RuntimeException {

    private final PromoProblem problem;

    PromoRejectedException(PromoProblem problem) {
        super(problem.reason().name());
        this.problem = problem;
    }

    PromoProblem problem() {
        return problem;
    }
}
