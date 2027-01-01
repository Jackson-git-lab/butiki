package ci.butiki.commerce.orders;

import java.time.Duration;
import java.util.List;

/** Commande refusée, avec un code stable pour l'API (voir {@link CheckoutErrors}). */
public class OrderRejectedException extends RuntimeException {

    public enum Reason {
        /** Champs invalides ; {@link #fields()} dit lesquels. */
        INVALID,
        KEY_MISSING,
        SHOP_NOT_FOUND,
        /** Le panier a changé depuis que le client l'a vu ; {@link #cart()} donne l'état actuel. */
        CART_CHANGED,
        /** Prix ou frais de livraison changés ; {@link #payableAmount()} donne le total actuel. */
        TOTAL_CHANGED,
        PAYMENT_METHOD_UNAVAILABLE,
        /** Clé d'idempotence déjà utilisée pour une autre commande. */
        KEY_REUSED,
        /** Trop de commandes avec ce numéro ; {@link #retryAfter()} dit quand réessayer. */
        TOO_MANY,
        /** Code promo refusé ; {@link #promoProblem()} dit pourquoi et {@link #cart()} donne le panier sans remise. */
        PROMO_REJECTED,
        /** La boutique n'accepte pas cette commande ; le motif n'est jamais dit à l'acheteur. */
        UNAVAILABLE
    }

    private final Reason reason;
    private final List<String> fields;
    private final PricedCart cart;
    private final Long payableAmount;
    private final Duration retryAfter;
    private final PromoProblem promoProblem;

    private OrderRejectedException(
            Reason reason, List<String> fields, PricedCart cart, Long payableAmount, Duration retryAfter) {
        this(reason, fields, cart, payableAmount, retryAfter, null);
    }

    private OrderRejectedException(
            Reason reason,
            List<String> fields,
            PricedCart cart,
            Long payableAmount,
            Duration retryAfter,
            PromoProblem promoProblem) {
        super(reason.name());
        this.reason = reason;
        this.fields = List.copyOf(fields);
        this.cart = cart;
        this.payableAmount = payableAmount;
        this.retryAfter = retryAfter;
        this.promoProblem = promoProblem;
    }

    static OrderRejectedException of(Reason reason) {
        return new OrderRejectedException(reason, List.of(), null, null, null);
    }

    static OrderRejectedException invalid(List<String> fields) {
        return new OrderRejectedException(Reason.INVALID, fields, null, null, null);
    }

    static OrderRejectedException cartChanged(PricedCart cart) {
        return new OrderRejectedException(Reason.CART_CHANGED, List.of(), cart, null, null);
    }

    static OrderRejectedException totalChanged(long payableAmount) {
        return new OrderRejectedException(Reason.TOTAL_CHANGED, List.of(), null, payableAmount, null);
    }

    static OrderRejectedException promoRejected(PromoProblem problem, PricedCart cartWithoutDiscount) {
        return new OrderRejectedException(Reason.PROMO_REJECTED, List.of(), cartWithoutDiscount, null, null, problem);
    }

    static OrderRejectedException tooMany(Duration retryAfter) {
        return new OrderRejectedException(Reason.TOO_MANY, List.of(), null, null, retryAfter);
    }

    public Reason reason() {
        return reason;
    }

    public List<String> fields() {
        return fields;
    }

    public PricedCart cart() {
        return cart;
    }

    public Long payableAmount() {
        return payableAmount;
    }

    public Duration retryAfter() {
        return retryAfter;
    }

    public PromoProblem promoProblem() {
        return promoProblem;
    }
}
