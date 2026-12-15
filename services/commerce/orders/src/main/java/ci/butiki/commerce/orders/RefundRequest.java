package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;

/**
 * Remboursement demandé par le commerçant.
 *
 * @param amount montant rendu au client, pour un remboursement déclaré (au plus le prix de la commande)
 * @param declaredOn jour où le commerçant a remboursé, pour un remboursement déclaré
 */
public record RefundRequest(
        @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        RefundMode mode,

        @Positive @Schema(nullable = true, description = "Obligatoire pour DECLARED_BY_MERCHANT, absent sinon")
        Long amount,

        @Schema(nullable = true, description = "Obligatoire pour DECLARED_BY_MERCHANT, absent sinon")
        LocalDate declaredOn) {}
