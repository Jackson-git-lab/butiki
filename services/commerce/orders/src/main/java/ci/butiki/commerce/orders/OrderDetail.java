package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Une commande vue par le commerçant : contenu, client, livraison et historique des statuts.
 *
 * @param discountAmount remise du code promo ; 0 sans code
 * @param promoCode code promo utilisé ; null sans code
 * @param nextStatuses statuts que le commerçant peut donner maintenant à la commande
 * @param blockedPhoneId blocage du numéro du client, pour le lever ; absent s'il n'est pas bloqué
 */
public record OrderDetail(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentMethod paymentMethod,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PlacedOrderResponse.PlacedOrderBuyer customer,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PlacedOrderResponse.PlacedOrderDelivery delivery,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<PlacedOrderResponse.PlacedOrderLine> lines,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long subtotalAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long deliveryAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long discountAmount,
        String promoCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Change> history,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Set<OrderStatus> nextStatuses,
        UUID blockedPhoneId) {

    /** Une ligne de l'historique ; {@code from} est absent pour la création. */
    public record Change(
            OrderStatus from,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            OrderStatus to,

            String reason,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Actor actor,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant changedAt) {}

    /** À appeler dans la transaction de lecture : l'historique est chargé à la demande. */
    static OrderDetail of(Order order, Set<OrderStatus> nextStatuses, UUID blockedPhoneId) {
        PlacedOrderResponse base = PlacedOrderResponse.of(order, null, null);
        return new OrderDetail(
                base.id(),
                base.number(),
                base.status(),
                base.paymentMethod(),
                base.createdAt(),
                base.customer(),
                base.delivery(),
                base.lines(),
                base.subtotalAmount(),
                base.deliveryAmount(),
                base.discountAmount(),
                base.promoCode(),
                base.totalAmount(),
                base.currency(),
                order.getHistory().stream()
                        .map(c -> new Change(
                                c.getFromStatus(), c.getToStatus(), c.getReason(), c.getActor(), c.getChangedAt()))
                        .toList(),
                nextStatuses,
                blockedPhoneId);
    }
}
