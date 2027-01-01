package ci.butiki.commerce.catalog;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Signaler un produit ou une boutique, sans connexion ni contact demandé. */
@RestController
@Tag(name = "Vitrine")
class PublicReportController {

    static final int MAX_COMMENT = 300;

    @Schema(name = "ProductReportRequest")
    record Body(
            @Schema(description = "Produit visé ; absent : la boutique")
            UUID productId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ReportReason reason,

            @Schema(description = "300 caractères au plus, sans donnée personnelle")
            String comment) {}

    private final ProductReports reports;

    PublicReportController(ProductReports reports) {
        this.reports = reports;
    }

    @PostMapping("/public/shops/{slug}/reports")
    @Operation(
            summary = "Signaler un produit ou la boutique",
            description = "Sans connexion. La réponse est la même que le signalement soit gardé ou non (boutique ou"
                    + " produit inconnu, déjà signalé, plus de 5 par heure depuis la même adresse).")
    @ApiResponse(responseCode = "202", description = "Reçu")
    @ApiResponse(responseCode = "400", description = "report.invalid : motif absent ou commentaire trop long")
    ResponseEntity<Void> reportToShop(@PathVariable String slug, @RequestBody Body body, HttpServletRequest http) {
        String comment = body.comment() == null ? "" : body.comment().strip();
        if (body.reason() == null || comment.codePointCount(0, comment.length()) > MAX_COMMENT) {
            throw new ReportRejectedException(ReportRejectedException.Reason.INVALID_REPORT);
        }
        reports.submit(
                slug,
                body.productId(),
                body.reason(),
                comment.isEmpty() ? null : comment,
                PublicSearchController.clientIp(http));
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .cacheControl(CacheControl.noStore())
                .build();
    }
}
