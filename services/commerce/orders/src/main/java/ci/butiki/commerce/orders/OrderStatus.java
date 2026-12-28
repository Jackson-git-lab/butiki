package ci.butiki.commerce.orders;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Statuts d'une commande et transitions permises.
 *
 * <ul>
 *   <li>en ligne (Wave, carte) : PENDING_PAYMENT → PAID → PREPARING → SHIPPED → DELIVERED ;
 *   <li>à la livraison : PENDING_PAYMENT → PREPARING → SHIPPED → DELIVERED ;
 *   <li>PENDING_PAYMENT → CANCELLED dans les deux cas (stock insuffisant, paiement échoué ou expiré…).
 * </ul>
 *
 * <p>Payée en ligne, une commande n'est plus annulée mais remboursée : l'argent a déjà été encaissé. Payée à la
 * livraison, elle passe directement en préparation, et peut être annulée jusqu'à la remise au client (refus à la
 * porte, par exemple).
 */
public enum OrderStatus {
    PENDING_PAYMENT,
    PAID,
    PREPARING,
    SHIPPED,
    DELIVERED,
    CANCELLED,
    REFUNDED;

    /** La commande n'est pas terminée : le client attend encore sa livraison, le commerçant a besoin de le joindre. */
    public static final Set<OrderStatus> IN_PROGRESS =
            Collections.unmodifiableSet(EnumSet.of(PENDING_PAYMENT, PAID, PREPARING, SHIPPED));

    /** Statuts que la commande peut prendre depuis celui-ci, selon le moyen de paiement. */
    public Set<OrderStatus> next(PaymentMethod method) {
        boolean online = method.isOnline();
        return switch (this) {
            case PENDING_PAYMENT -> online ? EnumSet.of(PAID, CANCELLED) : EnumSet.of(PREPARING, CANCELLED);
            case PAID -> EnumSet.of(PREPARING, REFUNDED);
            case PREPARING -> EnumSet.of(SHIPPED, online ? REFUNDED : CANCELLED);
            case SHIPPED -> EnumSet.of(DELIVERED, online ? REFUNDED : CANCELLED);
            case DELIVERED -> EnumSet.of(REFUNDED);
            case CANCELLED, REFUNDED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public boolean canBecome(OrderStatus target, PaymentMethod method) {
        return next(method).contains(target);
    }

    /** Plus aucun changement possible. */
    public boolean isFinal() {
        return this == CANCELLED || this == REFUNDED;
    }
}
