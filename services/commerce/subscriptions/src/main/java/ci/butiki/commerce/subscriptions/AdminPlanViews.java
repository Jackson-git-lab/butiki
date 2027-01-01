package ci.butiki.commerce.subscriptions;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.Instant;
import java.util.List;

/** Offres et tarifs vus par l'équipe ; les montants sont en unités mineures de leur devise. */
final class AdminPlanViews {

    private AdminPlanViews() {}

    record AdminPlanList(
            @Schema(requiredMode = RequiredMode.REQUIRED) List<AdminPlan> plans,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Devises où un prix peut être fixé")
            List<AdminPlanCurrency> currencies,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Durée de l'essai gratuit, en jours")
            int trialDays,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Préavis d'un changement de prix, en jours")
            int noticeDays) {}

    record AdminPlanCurrency(
            @Schema(requiredMode = RequiredMode.REQUIRED) String code,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Nombre de décimales")
            int exponent) {}

    record AdminPlan(
            @Schema(requiredMode = RequiredMode.REQUIRED) String code,
            @Schema(requiredMode = RequiredMode.REQUIRED) String name,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Proposée à la vente")
            boolean active,

            @Schema(requiredMode = RequiredMode.REQUIRED) int maxProducts,

            @Schema(description = "Absent : pas de plafond") Integer maxStaff,

            @Schema(requiredMode = RequiredMode.REQUIRED) int periodMonths,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Fonctions incluses, triées")
            List<String> features,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Prix en vigueur et à venir")
            List<AdminPlanPrice> prices) {}

    record AdminPlanPrice(
            @Schema(requiredMode = RequiredMode.REQUIRED) String currency,
            @Schema(requiredMode = RequiredMode.REQUIRED) long amount,
            @Schema(requiredMode = RequiredMode.REQUIRED) Instant validFrom,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Pas encore en vigueur")
            boolean upcoming) {}

    record AdminPriceRequest(
            String currency,
            Long amount,

            @Schema(description = "Absent seulement pour le premier prix d'une devise : il s'applique tout de suite")
            Instant validFrom,

            @Schema(description = "3 à 500 caractères") String reason) {}

    record AdminAvailabilityRequest(
            Boolean active,

            @Schema(description = "3 à 500 caractères") String reason) {}
}
