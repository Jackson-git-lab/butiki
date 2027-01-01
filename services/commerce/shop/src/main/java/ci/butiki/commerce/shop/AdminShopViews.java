package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Ce que l'administration voit des boutiques : jamais le thème, et des informations légales seulement les contacts que
 * la boutique en ligne publie déjà.
 */
final class AdminShopViews {

    private AdminShopViews() {}

    record ShopSummary(
            @Schema(requiredMode = RequiredMode.REQUIRED) UUID id,
            @Schema(requiredMode = RequiredMode.REQUIRED) String slug,
            @Schema(requiredMode = RequiredMode.REQUIRED) String name,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Code ISO du pays")
            String country,

            @Schema(requiredMode = RequiredMode.REQUIRED) ShopStatus status,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "En pause pour impayé")
            boolean paused,

            @Schema(requiredMode = RequiredMode.REQUIRED) ModerationStatus moderation,

            @Schema(description = "Date de la dernière décision de modération")
            Instant moderatedAt,

            @Schema(requiredMode = RequiredMode.REQUIRED) Instant createdAt) {}

    record ShopPage(
            @Schema(requiredMode = RequiredMode.REQUIRED) List<ShopSummary> items,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Total des boutiques qui correspondent")
            long total,

            @Schema(requiredMode = RequiredMode.REQUIRED) int limit,
            @Schema(requiredMode = RequiredMode.REQUIRED) int offset) {}

    record ModerationEntry(
            @Schema(requiredMode = RequiredMode.REQUIRED) UUID id,
            @Schema(requiredMode = RequiredMode.REQUIRED) ModerationAction action,
            @Schema(requiredMode = RequiredMode.REQUIRED) ModerationStatus previousStatus,
            @Schema(requiredMode = RequiredMode.REQUIRED) ModerationStatus newStatus,
            @Schema(requiredMode = RequiredMode.REQUIRED) String reason,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Identifiant interne du compte de l'équipe")
            UUID actorAccountId,

            @Schema(requiredMode = RequiredMode.REQUIRED) Instant createdAt) {}

    record ShopDetail(
            @Schema(requiredMode = RequiredMode.REQUIRED) ShopSummary summary,
            @Schema(requiredMode = RequiredMode.REQUIRED) ShopCategory category,
            @Schema(requiredMode = RequiredMode.REQUIRED) ShopTemplate template,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Identifiant interne du compte propriétaire")
            UUID ownerAccountId,

            Instant publishedAt,

            @Schema(description = "Motif de la dernière décision")
            String moderationReason,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Du plus récent au plus ancien")
            List<ModerationEntry> history,

            @Schema(description = "Contacts publiés par la boutique en ligne ; absents si elle ne l'est pas")
            ShopContacts contacts) {}

    record ShopContacts(
            @Schema(requiredMode = RequiredMode.REQUIRED) String sellerName,
            @Schema(requiredMode = RequiredMode.REQUIRED) String address,
            @Schema(requiredMode = RequiredMode.REQUIRED) String email,
            @Schema(requiredMode = RequiredMode.REQUIRED) String phone) {}

    record ModerationRequest(
            @Schema(requiredMode = RequiredMode.REQUIRED) ModerationAction action,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "3 à 500 caractères, sans donnée personnelle")
            String reason) {}

    record ReopeningRequest(
            @Schema(requiredMode = RequiredMode.REQUIRED, description = "3 à 500 caractères, sans donnée personnelle")
            String reason) {}

    record ReopeningResponse(
            @Schema(
                    requiredMode = RequiredMode.REQUIRED,
                    description = "Le compte de paiement avait déjà été fermé : le paiement en ligne n'est pas rétabli")
            boolean paymentAccountClosed) {}
}
