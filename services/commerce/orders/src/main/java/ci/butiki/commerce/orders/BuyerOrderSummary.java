package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Une commande dans la liste de l'acheteur. */
public record BuyerOrderSummary(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OrderStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) DeliveryQuote.Method deliveryMethod,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int itemCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long payableAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency) {

    static BuyerOrderSummary of(Order order) {
        DeliveryAddress address = order.getDelivery();
        return new BuyerOrderSummary(
                order.getId(),
                order.getNumber(),
                order.getStatus(),
                address == null ? DeliveryQuote.Method.PICKUP : address.getMethod(),
                order.getCreatedAt(),
                order.getLines().stream().mapToInt(OrderLine::getQuantity).sum(),
                order.getPayableAmount(),
                order.getCurrency());
    }
}
