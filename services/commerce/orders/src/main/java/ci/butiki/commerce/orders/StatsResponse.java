package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Statistiques de la boutique sur une période. Une vente est une commande réellement payée : payée en ligne (payée,
 * en préparation, expédiée ou livrée) ou payée à la livraison une fois livrée. Les commandes annulées et remboursées
 * n'y comptent jamais ; elles figurent à part dans {@code byStatus}.
 *
 * @param currency devise de la boutique (ISO 4217), celle de tous les montants (unités mineures)
 * @param timeZone fuseau du pays de la boutique : les jours et les semaines (du lundi) y sont comptés
 * @param revenueChangeBps évolution du chiffre d'affaires par rapport à la période précédente, en points de base ;
 *     absente si la période précédente n'a aucune vente
 * @param orderCountChangeBps évolution du nombre de ventes, en points de base ; absente si la période précédente n'a
 *     aucune vente
 */
public record StatsResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String currency,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String timeZone,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant generatedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate from,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate to,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String granularity,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SalesTotals totals,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SalesTotals previousTotals,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate previousFrom,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate previousTo,
        Long revenueChangeBps,
        Long orderCountChangeBps,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<SalesPoint> series,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<StatusShare> byStatus,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentRates onlinePayments,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<TopProduct> topProducts,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) DashboardResponse.LowStock lowStock) {

    /**
     * @param revenue chiffre d'affaires en unités mineures
     * @param averageBasket panier moyen en unités mineures (0 sans vente)
     */
    public record SalesTotals(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long orderCount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long revenue,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long averageBasket) {}

    /** @param start premier jour du point (le lundi d'une semaine, le premier d'un mois) */
    public record SalesPoint(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            LocalDate start,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long orderCount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long revenue) {}

    /** Commandes créées sur la période, par statut ; tous les statuts figurent, même à zéro. */
    public record StatusShare(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            OrderStatus status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long count) {}

    /**
     * Commandes à payer en ligne créées sur la période.
     *
     * @param paid payées (y compris celles remboursées ensuite)
     * @param abandoned annulées faute de paiement
     * @param pending encore en attente de paiement
     * @param paidRateBps part des payées parmi les payées et les abandonnées, en points de base ; absente s'il n'y en
     *     a aucune
     */
    public record PaymentRates(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long paid,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long abandoned,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long pending,

            Long paidRateBps) {}

    /**
     * @param quantity unités vendues
     * @param revenue montant des lignes vendues (avant remise de code promo)
     */
    public record TopProduct(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long quantity,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long revenue) {}
}
