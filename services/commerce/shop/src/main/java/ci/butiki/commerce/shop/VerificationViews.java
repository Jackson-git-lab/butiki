package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Vérification du vendeur, vue par le propriétaire et par l'équipe. Aucune pièce, aucune donnée de Jèko. */
final class VerificationViews {

    private VerificationViews() {}

    record VerificationResponse(
            @Schema(requiredMode = RequiredMode.REQUIRED) VerificationState state,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "La vitrine affiche le badge")
            boolean identityVerified,

            @Schema(description = "Date de la vérification") Instant verifiedAt) {}

    record VerificationEntry(
            @Schema(requiredMode = RequiredMode.REQUIRED) UUID shopId,
            @Schema(requiredMode = RequiredMode.REQUIRED) String slug,
            @Schema(requiredMode = RequiredMode.REQUIRED) String name,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Code ISO du pays")
            String country,

            @Schema(requiredMode = RequiredMode.REQUIRED) VerificationState state,

            @Schema(description = "Nouveau nom du vendeur, seulement s'il attend une confirmation")
            String sellerName,

            Instant verifiedAt,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Dernier changement de statut")
            Instant changedAt) {}

    record VerificationPage(
            @Schema(requiredMode = RequiredMode.REQUIRED) List<VerificationEntry> items,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Total des boutiques qui correspondent")
            long total,

            @Schema(requiredMode = RequiredMode.REQUIRED) int limit,
            @Schema(requiredMode = RequiredMode.REQUIRED) int offset) {}

    record DecisionRequest(
            @Schema(requiredMode = RequiredMode.REQUIRED) VerificationDecision decision,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "3 à 500 caractères, sans donnée personnelle")
            String reason,

            @Schema(description = "Nom examiné ; exigé pour CONFIRM_NAME, qui est refusé s'il a changé entre-temps")
            String sellerName) {}
}
