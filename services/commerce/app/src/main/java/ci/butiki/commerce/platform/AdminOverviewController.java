package ci.butiki.commerce.platform;

import ci.butiki.commerce.catalog.ReportFigures;
import ci.butiki.commerce.orders.OrderFigures;
import ci.butiki.commerce.shop.ShopFigures;
import ci.butiki.commerce.subscriptions.SubscriptionFigures;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tableau de bord de l'équipe Butiki, part de Commerce. */
@RestController
@Tag(name = "Administration")
class AdminOverviewController {

    static final Duration ORDER_PERIOD = Duration.ofDays(30);

    private final ShopFigures shops;
    private final OrderFigures orders;
    private final SubscriptionFigures subscriptions;
    private final ReportFigures reports;
    private final OverviewCache cache;
    private final Clock clock;

    AdminOverviewController(
            ShopFigures shops,
            OrderFigures orders,
            SubscriptionFigures subscriptions,
            ReportFigures reports,
            OverviewCache cache,
            Clock clock) {
        this.shops = shops;
        this.orders = orders;
        this.subscriptions = subscriptions;
        this.reports = reports;
        this.cache = cache;
        this.clock = clock;
    }

    @GetMapping("/admin/overview")
    @PreAuthorize("@platformAccess.staff()")
    @Operation(
            summary = "Tableau de bord",
            description = "SUPPORT ou ADMIN. Boutiques par pays et statut, commandes et volume des 30 derniers jours"
                    + " par devise, abonnements et éléments à traiter. Calculé au plus toutes les 5 minutes.")
    @ApiResponse(responseCode = "200", description = "Les chiffres")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    ResponseEntity<AdminOverview> readAdminOverview() {
        AdminOverview overview = cache.get().orElseGet(this::compute);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(overview);
    }

    private AdminOverview compute() {
        Instant now = clock.instant();
        var overview = new AdminOverview(
                now,
                shops.byCountryAndStatus(),
                orders.since(now.minus(ORDER_PERIOD)),
                subscriptions.byStatus(),
                shops.verificationsToReview(),
                reports.open());
        cache.put(overview);
        return overview;
    }
}
