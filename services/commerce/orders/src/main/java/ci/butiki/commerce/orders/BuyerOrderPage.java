package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Une page des commandes de l'acheteur. */
public record BuyerOrderPage(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<BuyerOrderSummary> items,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int page,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int size,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalItems,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int totalPages) {}
