package ci.butiki.commerce.orders;

import java.util.List;

/** Demande refusée sur la livraison, avec un code stable pour l'API (voir {@link DeliveryErrors}). */
public class DeliveryRejectedException extends RuntimeException {

    public enum Reason {
        /** Champs invalides ; {@link #details()} dit lesquels. */
        INVALID,
        /** Communes déjà dans une autre zone ; {@link #details()} dit lesquelles. */
        AREA_TAKEN,
        ZONE_NOT_FOUND,
        TOO_MANY_ZONES,
        /** Commune livrée par aucune zone. */
        UNKNOWN_AREA,
        PICKUP_UNAVAILABLE,
        PICKUP_POINT_NOT_FOUND,
        TOO_MANY_PICKUP_POINTS,
        /** Plusieurs points de retrait et aucun choisi. */
        PICKUP_POINT_REQUIRED,
        /** Point de retrait fermé ou supprimé entre-temps. */
        PICKUP_POINT_UNAVAILABLE,
        /** L'offre de la boutique n'inclut pas les points de retrait. */
        NOT_IN_PLAN,
        /** Réglages modifiés en même temps par quelqu'un d'autre. */
        CONFLICT
    }

    private final Reason reason;
    private final List<String> details;

    DeliveryRejectedException(Reason reason) {
        this(reason, List.of());
    }

    DeliveryRejectedException(Reason reason, List<String> details) {
        super(reason.name());
        this.reason = reason;
        this.details = List.copyOf(details);
    }

    public Reason reason() {
        return reason;
    }

    public List<String> details() {
        return details;
    }
}
