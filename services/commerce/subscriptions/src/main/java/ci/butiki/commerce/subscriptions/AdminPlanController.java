package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.subscriptions.AdminPlanViews.AdminAvailabilityRequest;
import ci.butiki.commerce.subscriptions.AdminPlanViews.AdminPlan;
import ci.butiki.commerce.subscriptions.AdminPlanViews.AdminPlanList;
import ci.butiki.commerce.subscriptions.AdminPlanViews.AdminPriceRequest;
import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Offres et tarifs, pour l'équipe Butiki : le support consulte, seul un administrateur modifie (ADR 0025). */
@RestController
@Tag(name = "Offres")
@RequestMapping("/admin/plans")
class AdminPlanController {

    private final AdminPlans plans;

    AdminPlanController(AdminPlans plans) {
        this.plans = plans;
    }

    @GetMapping
    @PreAuthorize("@platformAccess.staff()")
    @Operation(
            summary = "Offres et tarifs",
            description = "SUPPORT ou ADMIN. Toutes les offres, proposées ou non, avec leurs plafonds, leurs fonctions,"
                    + " les prix en vigueur et à venir, et la durée de l'essai.")
    @ApiResponse(responseCode = "200", description = "Les offres")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    ResponseEntity<AdminPlanList> listAdminPlans() {
        return noStore(plans.list());
    }

    @PostMapping("/{code}/prices")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Ajouter un prix à une offre",
            description = "ADMIN seulement, avec une authentification récente. Le prix s'applique à partir de sa date,"
                    + " 30 jours au moins plus tard sauf pour le premier prix d'une devise. Une échéance déjà ouverte"
                    + " garde le sien. Le changement est journalisé.")
    @ApiResponse(responseCode = "200", description = "L'offre à jour")
    @ApiResponse(responseCode = "400", description = "plans.change-invalid, plans.notice-too-short")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "plans.not-found")
    @ApiResponse(responseCode = "409", description = "plans.price-exists")
    ResponseEntity<AdminPlan> addAdminPlanPrice(
            @PathVariable String code, @RequestBody AdminPriceRequest body, @AuthenticationPrincipal Jwt jwt) {
        if (body == null) {
            throw new SubscriptionRejectedException(Reason.INVALID_PLAN_CHANGE);
        }
        return noStore(plans.addPrice(
                code,
                body.currency(),
                body.amount(),
                body.validFrom(),
                body.reason(),
                UUID.fromString(jwt.getSubject())));
    }

    @PutMapping("/{code}/availability")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Proposer ou retirer une offre",
            description =
                    "ADMIN seulement, avec une authentification récente. Une offre sans prix en vigueur ne peut pas"
                            + " être proposée ; l'offre appliquée à l'ouverture des boutiques reste proposée. Les abonnements"
                            + " existants ne changent pas. Le changement est journalisé.")
    @ApiResponse(responseCode = "200", description = "L'offre à jour")
    @ApiResponse(responseCode = "400", description = "plans.change-invalid")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "plans.not-found")
    @ApiResponse(responseCode = "409", description = "plans.no-price, plans.default-plan")
    ResponseEntity<AdminPlan> setAdminPlanAvailability(
            @PathVariable String code, @RequestBody AdminAvailabilityRequest body, @AuthenticationPrincipal Jwt jwt) {
        if (body == null) {
            throw new SubscriptionRejectedException(Reason.INVALID_PLAN_CHANGE);
        }
        return noStore(plans.setAvailability(code, body.active(), body.reason(), UUID.fromString(jwt.getSubject())));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
