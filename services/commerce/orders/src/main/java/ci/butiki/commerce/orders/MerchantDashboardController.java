package ci.butiki.commerce.orders;

import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Accueil du back-office, pour le propriétaire et ses employés : l'accès à {@code /shops/{shopId}/…} est vérifié
 * avant d'arriver ici, et la boutique courante est posée.
 */
@StaffAccess(StaffPermission.STATS)
@RestController
@RequestMapping("/shops/{shopId}/dashboard")
@Tag(name = "Accueil")
class MerchantDashboardController {

    private final MerchantDashboard dashboard;

    MerchantDashboardController(MerchantDashboard dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping
    @Operation(
            summary = "Lire l'accueil",
            description = "Ventes du jour et de la semaine (fuseau du pays de la boutique, commandes annulées ou"
                    + " remboursées exclues), commandes à traiter et produits en stock bas.")
    DashboardResponse getDashboard(@PathVariable UUID shopId) {
        return dashboard.get();
    }
}
