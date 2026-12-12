package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * L'accueil du back-office en une réponse : ventes, commandes à traiter et produits en stock bas.
 *
 * @param currency devise de la boutique (ISO 4217), celle de tous les montants
 * @param timeZone fuseau du pays de la boutique : les bornes du jour et de la semaine y sont calculées
 */
public record DashboardResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String timeZone,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant generatedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Sales today,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Sales week,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ToHandle toHandle,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LowStock lowStock) {

    /**
     * Ventes d'une période : commandes non annulées ni remboursées (une commande à payer en ligne compte une fois
     * payée).
     *
     * @param revenue chiffre d'affaires en unités mineures de la devise
     * @param since début de la période (inclus)
     */
    public record Sales(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant since,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long orderCount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long revenue) {}

    /**
     * Les commandes de l'onglet « à traiter » du back-office : à payer à la livraison, payées, en préparation.
     *
     * @param awaitingCashOnDelivery à payer à la livraison, pas encore prises en charge
     */
    public record ToHandle(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long total,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long awaitingCashOnDelivery,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long paid,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long preparing) {}

    /**
     * @param total tous les produits en vente en stock bas
     * @param items les moins fournis d'abord
     */
    public record LowStock(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long total,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<LowStockProduct> items) {}

    /**
     * @param stockQuantity stock restant (0 : épuisé)
     * @param threshold niveau d'alerte appliqué à ce produit
     */
    public record LowStockProduct(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int stockQuantity,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int threshold) {}
}
