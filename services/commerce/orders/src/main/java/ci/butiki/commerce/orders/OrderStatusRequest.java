package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Le statut que le commerçant donne à la commande : PREPARING, SHIPPED, DELIVERED ou CANCELLED. */
public record OrderStatusRequest(
        @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        OrderStatus status) {}
