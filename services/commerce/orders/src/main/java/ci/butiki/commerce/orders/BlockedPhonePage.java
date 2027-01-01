package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Une page de numéros bloqués : le contrat de l'API ne dépend pas de la classe Page de Spring. */
public record BlockedPhonePage(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<BlockedPhoneResponse> items,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int page,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int size,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalItems,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int totalPages) {}
