package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * La fiche d'un client : ses coordonnées, ses adresses et ses dernières commandes.
 *
 * @param orders les 50 dernières commandes, les plus récentes d'abord ; l'export les donne toutes
 */
public record CustomerDetail(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CustomerResponse customer,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<CustomerAddressResponse> addresses,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<OrderSummary> orders) {}
