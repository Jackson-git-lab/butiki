package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Une page de commandes : le contrat de l'API ne dépend pas de la classe Page de Spring. */
public record OrderPage(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<OrderSummary> items,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int page,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int size,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalItems,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int totalPages) {}
