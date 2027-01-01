package ci.butiki.commerce.catalog;

import ci.butiki.commerce.catalog.ReportViews.DecisionRequest;
import ci.butiki.commerce.catalog.ReportViews.ReasonRequest;
import ci.butiki.commerce.catalog.ReportViews.Report;
import ci.butiki.commerce.catalog.ReportViews.ReportPage;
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

/** Signalements et retrait de produits, pour l'équipe Butiki (ADR 0025). */
@RestController
@Tag(name = "Modération")
@RequestMapping("/admin/reports")
class AdminReportController {

    static final int MAX_PAGE = 100;

    private final ReportModeration moderation;

    AdminReportController(ReportModeration moderation) {
        this.moderation = moderation;
    }

    @GetMapping
    @PreAuthorize("@platformAccess.staff()")
    @Operation(
            summary = "Lister les signalements",
            description = "SUPPORT ou ADMIN. Les plus récents d'abord, par statut (ouverts par défaut), 100 au plus par"
                    + " page.")
    @ApiResponse(responseCode = "200", description = "Une page de signalements")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    ResponseEntity<ReportPage> listProductReports(
            @RequestParam(defaultValue = "OPEN") ReportStatus status,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return noStore(moderation.list(status, Math.clamp(limit, 1, MAX_PAGE), Math.max(offset, 0)));
    }

    @PostMapping("/{id}/decision")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Traiter un signalement",
            description = "ADMIN seulement, avec une authentification de moins de 10 minutes et un motif. UPHOLD retire"
                    + " le produit signalé et clôt ses autres signalements ouverts ; DISMISS classe sans suite. La"
                    + " décision est journalisée.")
    @ApiResponse(responseCode = "200", description = "Le signalement traité")
    @ApiResponse(responseCode = "400", description = "report.decision-invalid")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "report.not-found")
    @ApiResponse(responseCode = "409", description = "report.already-decided")
    ResponseEntity<Report> decideProductReport(
            @PathVariable UUID id, @RequestBody DecisionRequest body, @AuthenticationPrincipal Jwt jwt) {
        return noStore(moderation.decide(id, body.decision(), body.reason(), actor(jwt)));
    }

    @PostMapping("/{id}/erasure")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Effacer le contenu personnel d'un signalement",
            description = "ADMIN seulement, avec une authentification récente et un motif. Efface le commentaire et"
                    + " l'empreinte d'adresse, pour une demande d'effacement reçue par e-mail.")
    @ApiResponse(responseCode = "200", description = "Le signalement sans commentaire")
    @ApiResponse(responseCode = "400", description = "report.decision-invalid")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "report.not-found")
    ResponseEntity<Report> eraseProductReport(
            @PathVariable UUID id, @RequestBody ReasonRequest body, @AuthenticationPrincipal Jwt jwt) {
        return noStore(moderation.erase(id, body.reason(), actor(jwt)));
    }

    @PostMapping("/products/{shopId}/{productId}/restore")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Rétablir un produit retiré",
            description = "ADMIN seulement, avec une authentification récente et un motif. Le produit reste en"
                    + " brouillon : le commerçant le remet en vente.")
    @ApiResponse(responseCode = "204", description = "Produit rétabli")
    @ApiResponse(responseCode = "400", description = "report.decision-invalid")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "report.not-found")
    @ApiResponse(responseCode = "409", description = "product.not-removed")
    ResponseEntity<Void> restoreProduct(
            @PathVariable UUID shopId,
            @PathVariable UUID productId,
            @RequestBody ReasonRequest body,
            @AuthenticationPrincipal Jwt jwt) {
        moderation.restore(shopId, productId, body.reason(), actor(jwt));
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    private static UUID actor(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
