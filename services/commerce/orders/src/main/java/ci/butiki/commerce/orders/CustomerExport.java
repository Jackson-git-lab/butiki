package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/**
 * Toutes les données que la boutique garde sur un client : fiche, adresses et commandes complètes.
 *
 * @param phoneBlockedAt date du blocage de son numéro ; absente s'il n'est pas bloqué
 */
public record CustomerExport(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant exportedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CustomerResponse customer,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<CustomerAddressResponse> addresses,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<PlacedOrderResponse> orders,
        Instant phoneBlockedAt) {}
