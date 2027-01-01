package ci.butiki.commerce.catalog;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Ce que voit et envoie l'écran Modération de l'administration. */
final class ReportViews {

    private ReportViews() {}

    @Schema(name = "AdminReport")
    record Report(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID shopId,

            String shopName,
            String shopSlug,
            UUID productId,
            String productName,
            ProductModerationStatus productModeration,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ReportReason reason,

            String comment,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ReportSource source,

            String matchedWord,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ReportStatus status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt,

            Instant decidedAt,

            @Schema(description = "Motif de la dernière décision")
            String decisionReason) {}

    @Schema(name = "AdminReportPage")
    record ReportPage(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Report> items,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long total,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int limit,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int offset) {}

    enum Decision {
        /** Classer sans suite. */
        DISMISS,
        /** Fondé : le produit signalé est retiré. Pour une boutique, la modération se fait sur sa fiche. */
        UPHOLD
    }

    @Schema(name = "ReportDecisionRequest")
    record DecisionRequest(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Decision decision,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "3 à 500 caractères, sans donnée personnelle ; montré au commerçant au retrait")
            String reason) {}

    @Schema(name = "ReportReasonRequest")
    record ReasonRequest(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "3 à 500 caractères")
            String reason) {}
}
