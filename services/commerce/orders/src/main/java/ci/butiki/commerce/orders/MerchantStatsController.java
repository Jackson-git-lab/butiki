package ci.butiki.commerce.orders;

import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Statistiques de la boutique, pour le propriétaire et ses employés : l'accès à {@code /shops/{shopId}/…} est
 * vérifié avant d'arriver ici, et la boutique courante est posée.
 */
@StaffAccess(StaffPermission.STATS)
@RestController
@RequestMapping("/shops/{shopId}/stats")
@Tag(name = "Statistiques")
class MerchantStatsController {

    private final MerchantStats stats;

    MerchantStatsController(MerchantStats stats) {
        this.stats = stats;
    }

    @GetMapping("/overview")
    @Operation(
            summary = "Lire les statistiques",
            description = "Chiffre d'affaires, ventes, panier moyen, courbe, commandes par statut, paiements en ligne,"
                    + " produits les plus vendus et stock bas, avec l'évolution par rapport à la période précédente de"
                    + " même durée. Seules les commandes payées comptent dans les ventes. Période : 7, 30 ou 90"
                    + " derniers jours (30 par défaut), ou des dates (jours de la boutique, au plus 366 jours, pas dans"
                    + " le futur). Réponse gardée 60 secondes.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "400", description = "stats.invalid-period")
    StatsResponse getStats(
            @PathVariable UUID shopId,
            @Parameter(description = "7, 30 ou 90 derniers jours, jour courant compris") @RequestParam(required = false)
                    Integer days,
            @Parameter(description = "Premier jour d'une période personnalisée (avec to)")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate from,
            @Parameter(description = "Dernier jour d'une période personnalisée (avec from)")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate to,
            @Parameter(description = "Un point de la courbe par DAY, WEEK ou MONTH ; selon la durée par défaut")
                    @RequestParam(required = false)
                    StatsPeriod.Granularity granularity) {
        return stats.get(days, from, to, granularity);
    }
}
