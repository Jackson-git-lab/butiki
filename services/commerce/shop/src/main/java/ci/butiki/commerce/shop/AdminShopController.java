package ci.butiki.commerce.shop;

import ci.butiki.commerce.shop.AdminShopViews.ModerationRequest;
import ci.butiki.commerce.shop.AdminShopViews.ReopeningRequest;
import ci.butiki.commerce.shop.AdminShopViews.ReopeningResponse;
import ci.butiki.commerce.shop.AdminShopViews.ShopDetail;
import ci.butiki.commerce.shop.AdminShopViews.ShopPage;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Modération des boutiques, pour l'équipe Butiki. Joignable seulement depuis les adresses autorisées de la passerelle ;
 * le service revérifie le rôle et la validation en deux étapes du jeton (ADR 0025).
 */
@RestController
@Tag(name = "Modération")
@RequestMapping("/admin/shops")
class AdminShopController {

    static final int MAX_PAGE = 100;

    private final ShopModeration moderation;

    private final ShopClosures closures;

    AdminShopController(ShopModeration moderation, ShopClosures closures) {
        this.closures = closures;
        this.moderation = moderation;
    }

    @GetMapping
    @PreAuthorize("@platformAccess.staff()")
    @Operation(
            summary = "Lister les boutiques",
            description = "SUPPORT ou ADMIN. De la plus récente à la plus ancienne ; filtres facultatifs par"
                    + " modération (ACTIVE, SUSPENDED, BANNED), statut de publication et pays ; recherche q sur le nom"
                    + " ou l'adresse (60 caractères au plus). Aucune information légale ni contact dans la liste.")
    @ApiResponse(responseCode = "200", description = "Une page de boutiques")
    @ApiResponse(responseCode = "400", description = "shop.invalid-filter")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    ResponseEntity<ShopPage> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) ModerationStatus moderationStatus,
            @RequestParam(required = false) ShopStatus status,
            @RequestParam(required = false) String country,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        if ((country != null && !country.matches("[A-Z]{2}")) || (q != null && q.length() > 60)) {
            throw new ShopRejectedException(ShopRejectedException.Reason.INVALID_FILTER);
        }
        var filters = new ShopModeration.Filters(q, moderationStatus, status, country);
        return noStore(moderation.list(filters, Math.clamp(limit, 1, MAX_PAGE), Math.max(offset, 0)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@platformAccess.staff()")
    @Operation(
            summary = "Voir une boutique",
            description = "SUPPORT ou ADMIN. La fiche, les contacts publiés par la boutique en ligne et l'historique"
                    + " des décisions de modération, du plus récent au plus ancien.")
    @ApiResponse(responseCode = "200", description = "La fiche et son historique")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue")
    ResponseEntity<ShopDetail> get(@PathVariable UUID id) {
        return moderation
                .detail(id)
                .map(AdminShopController::noStore)
                .orElseThrow(ShopSettings.ShopNotFoundException::new);
    }

    @PostMapping("/{id}/moderation")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Suspendre, bannir ou réactiver une boutique",
            description = "ADMIN seulement, avec une authentification de moins de 10 minutes et un motif de 3 à 500"
                    + " caractères. La vitrine, le panier et les commandes sont fermés ; rien n'est supprimé."
                    + " SUSPEND depuis ACTIVE, BAN depuis ACTIVE ou SUSPENDED, REACTIVATE depuis SUSPENDED ou BANNED."
                    + " Chaque décision écrit une ligne du journal en ajout seul et publie"
                    + " commerce.shop.moderated.")
    @ApiResponse(responseCode = "200", description = "La fiche à jour")
    @ApiResponse(responseCode = "400", description = "shop.moderation-reason-invalid")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue")
    @ApiResponse(responseCode = "409", description = "shop.moderation-not-allowed")
    ResponseEntity<ShopDetail> moderate(
            @PathVariable UUID id, @RequestBody ModerationRequest body, @AuthenticationPrincipal Jwt jwt) {
        if (body.action() == null) {
            throw new ShopRejectedException(ShopRejectedException.Reason.INVALID_FILTER);
        }
        return noStore(moderation.moderate(id, body.action(), body.reason(), UUID.fromString(jwt.getSubject())));
    }

    @PostMapping("/{id}/reopening")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Rouvrir une boutique fermée",
            description = "ADMIN seulement, avec une authentification de moins de 10 minutes et un motif de 3 à 500"
                    + " caractères, dans les 30 jours qui suivent la fermeture. La boutique redevient un brouillon. Si le"
                    + " compte de paiement était déjà fermé, il n'est pas rétabli.")
    @ApiResponse(responseCode = "200", description = "Boutique rouverte")
    @ApiResponse(responseCode = "400", description = "shop.moderation-reason-invalid")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue")
    @ApiResponse(responseCode = "409", description = "shop.not-reopenable")
    ResponseEntity<ReopeningResponse> reopen(
            @PathVariable UUID id, @RequestBody ReopeningRequest body, @AuthenticationPrincipal Jwt jwt) {
        boolean closed = closures.reopen(id, body.reason(), UUID.fromString(jwt.getSubject()));
        return noStore(new ReopeningResponse(closed));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
