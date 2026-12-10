package ci.butiki.commerce.orders;

import java.util.UUID;

/** Changement de statut refusé par {@link OrderStatus} : la commande reste telle quelle. */
public class IllegalTransitionException extends RuntimeException {

    private final OrderStatus from;
    private final OrderStatus to;

    IllegalTransitionException(UUID orderId, OrderStatus from, OrderStatus to) {
        super("Commande " + orderId + " : " + from + " -> " + to + " interdit");
        this.from = from;
        this.to = to;
    }

    public OrderStatus getFrom() {
        return from;
    }

    public OrderStatus getTo() {
        return to;
    }
}
