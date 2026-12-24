package ci.butiki.payments.refund;

import ci.butiki.payments.review.Observed;
import ci.butiki.payments.review.ReviewRequest;
import ci.butiki.payments.review.Reviewers;
import ci.butiki.payments.review.TransferReviewApi;
import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vérification d'un remboursement au sort incertain par l'équipe Butiki (ADR 0026). Joignable seulement depuis les adresses
 * autorisées de la passerelle ; le service revérifie le rôle et la validation en deux étapes du jeton (ADR 0025).
 */
@RestController
@Tag(name = "Déblocage des transferts")
@RequestMapping("/admin/payments/shops/{shopId}/refunds")
@PreAuthorize("@platformAccess.admin()")
@RecentAuth
class RefundReviewController implements TransferReviewApi {

    record RefundReviewResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Observed observed,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            RefundResponse refund) {}

    private final Refunds refunds;
    private final Reviewers reviewers;

    RefundReviewController(Refunds refunds, Reviewers reviewers) {
        this.refunds = refunds;
        this.reviewers = reviewers;
    }

    @PostMapping("/{refundId}/review")
    @Operation(
            operationId = "reviewRefund",
            summary = "Vérifier un remboursement au sort incertain",
            description = "ADMIN seulement, avec une authentification de moins de 10 minutes. CHECK relit Jèko, au"
                    + " besoin avec l'identifiant du transfert, et applique sa réponse. NOT_SENT clôt un essai de plus"
                    + " de 24 h que Jèko ne connaît pas : le propriétaire peut alors relancer. Aucune"
                    + " décision n'envoie d'argent ; chacune est gardée dans un journal en ajout seul.")
    @ApiResponse(responseCode = "200", description = "Décision appliquée ; observed est la réponse de Jèko")
    @ApiResponse(responseCode = "400", description = "payment.invalid-reason, payment.invalid-decision")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "payment.not-found")
    @ApiResponse(
            responseCode = "409",
            description = "payment.not-in-review, payment.review-too-early, payment.transfer-found,"
                    + " payment.transfer-mismatch, payment.busy")
    @ApiResponse(responseCode = "503", description = "payment.provider-unavailable : rien n'est modifié")
    ResponseEntity<RefundReviewResponse> review(
            @PathVariable UUID shopId,
            @PathVariable UUID refundId,
            @RequestBody ReviewRequest body,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request) {
        var reviewed = refunds.review(shopId, refundId, body, reviewers.of(jwt, request));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new RefundReviewResponse(reviewed.observed(), RefundResponse.of(reviewed.refund())));
    }
}
