package ci.butiki.commerce.shop;

import ci.butiki.commerce.shop.VerificationViews.DecisionRequest;
import ci.butiki.commerce.shop.VerificationViews.VerificationPage;
import ci.butiki.commerce.shop.VerificationViews.VerificationResponse;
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

/** Vérifications des vendeurs, pour l'équipe Butiki (ADR 0025). */
@RestController
@Tag(name = "Modération")
@RequestMapping("/admin/shops")
class AdminVerificationController {

    static final int MAX_PAGE = 100;

    private final IdentityVerifications verifications;

    AdminVerificationController(IdentityVerifications verifications) {
        this.verifications = verifications;
    }

    @GetMapping("/verifications")
    @PreAuthorize("@platformAccess.staff()")
    @Operation(
            summary = "Lister les vérifications de vendeurs",
            description =
                    "SUPPORT ou ADMIN. Les boutiques qui ont un compte de paiement, de la plus récemment changée à"
                            + " la plus ancienne ; filtre facultatif par état. Aucune pièce ni donnée de Jèko.")
    @ApiResponse(responseCode = "200", description = "Une page")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    ResponseEntity<VerificationPage> listVerifications(
            @RequestParam(required = false) VerificationState status,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return noStore(verifications.list(status, Math.clamp(limit, 1, MAX_PAGE), Math.max(offset, 0)));
    }

    @PostMapping("/{id}/verification/decision")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Confirmer le nouveau nom du vendeur ou retirer le badge",
            description = "ADMIN seulement, avec une authentification de moins de 10 minutes et un motif de 3 à 500"
                    + " caractères. CONFIRM_NAME exige le nom examiné et un compte actif ; il rétablit aussi un badge"
                    + " retiré. Chaque décision est journalisée en ajout seul.")
    @ApiResponse(responseCode = "200", description = "La vérification à jour")
    @ApiResponse(responseCode = "400", description = "shop.moderation-reason-invalid, shop.invalid-filter")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue")
    @ApiResponse(responseCode = "409", description = "shop.verification-not-allowed")
    ResponseEntity<VerificationResponse> decideVerification(
            @PathVariable UUID id, @RequestBody DecisionRequest body, @AuthenticationPrincipal Jwt jwt) {
        if (body.decision() == null) {
            throw new ShopRejectedException(ShopRejectedException.Reason.INVALID_FILTER);
        }
        return noStore(verifications.decide(
                id, body.decision(), body.reason(), body.sellerName(), UUID.fromString(jwt.getSubject())));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
