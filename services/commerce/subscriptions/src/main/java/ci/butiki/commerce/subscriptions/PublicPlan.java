package ci.butiki.commerce.subscriptions;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Une offre pour un pays, en unités mineures de sa devise.
 *
 * @param available {@code false} : pas de prix dans la devise de ce pays
 * @param maxStaff {@code null} : pas de plafond
 * @param feeAmount frais de paiement ; {@code null} si le pays ne peut pas payer en ligne
 * @param grossAmount total payé, frais compris ; {@code null} comme {@code feeAmount}
 */
public record PublicPlan(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int maxProducts,
        Integer maxStaff,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int periodMonths,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean available,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        Long amount,
        Long feeAmount,
        Long grossAmount) {}
