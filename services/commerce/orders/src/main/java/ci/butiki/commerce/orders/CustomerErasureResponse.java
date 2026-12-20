package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/**
 * Résultat d'un effacement. Redemander l'effacement d'un client déjà effacé rend le même résultat.
 *
 * @param ordersKept commandes gardées pour la comptabilité, sans identité
 * @param addressesDeleted adresses supprimées
 */
public record CustomerErasureResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID customerId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant erasedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int ordersKept,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int addressesDeleted) {}
