package ci.butiki.payments.platformpayout;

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
 * Vérification d'un virement vers Butiki au sort incertain par l'équipe Butiki (ADR 0026). Joignable seulement depuis les adresses
 * autorisées de la passerelle ; le service revérifie le rôle et la validation en deux étapes du jeton (ADR 0025).
 */
@RestController
@Tag(name = "Déblocage des transferts")
@RequestMapping("/admin/payments/platform-payouts")
@PreAuthorize("@platformAccess.admin()")
@RecentAuth
class PlatformPayoutReviewController implements TransferReviewApi {

    record PlatformPayoutReviewResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Observed observed,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            PlatformPayoutResponse payout) {}

    record PlatformPayoutRetryRequest(
            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    minLength = 3,
                    maxLength = 500,
                    description = "Sans donnée personnelle")
            String reason) {}

    private final PlatformPayouts payouts;
    private final Reviewers reviewers;

    PlatformPayoutReviewController(PlatformPayouts payouts, Reviewers reviewers) {
        this.payouts = payouts;
        this.reviewers = reviewers;
    }

    @PostMapping("/{payoutId}/review")
    @Operation(
            operationId = "reviewPlatformPayout",
            summary = "Vérifier un virement vers Butiki au sort incertain",
            description = "ADMIN seulement, avec une authentification de moins de 10 minutes. CHECK relit Jèko, au"
                    + " besoin avec l'identifiant du transfert, et applique sa réponse. NOT_SENT clôt un essai de plus"
                    + " de 24 h que Jèko ne connaît pas : il peut alors être relancé. Aucune"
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
    ResponseEntity<PlatformPayoutReviewResponse> review(
            @PathVariable UUID payoutId,
            @RequestBody ReviewRequest body,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request) {
        var reviewed = payouts.review(payoutId, body, reviewers.of(jwt, request));
        return noStore(
                new PlatformPayoutReviewResponse(reviewed.observed(), PlatformPayoutResponse.of(reviewed.payout())));
    }

    @PostMapping("/{payoutId}/retry")
    @Operation(
            operationId = "retryPlatformPayout",
            summary = "Relancer un virement vers Butiki bloqué",
            description = "ADMIN seulement, avec une authentification de moins de 10 minutes, une fois la cause"
                    + " corrigée. L'argent ne part que vers le contact Wave configuré de Butiki ; la retenue après un"
                    + " changement de numéro reste appliquée.")
    @ApiResponse(responseCode = "200", description = "Virement remis en attente")
    @ApiResponse(responseCode = "400", description = "payment.invalid-reason, payment.invalid-decision")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "payment.not-found")
    @ApiResponse(
            responseCode = "409",
            description = "payment.not-retryable : il n'est pas bloqué, ou attend une vérification")
    ResponseEntity<PlatformPayoutResponse> retry(
            @PathVariable UUID payoutId,
            @RequestBody PlatformPayoutRetryRequest body,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request) {
        return noStore(PlatformPayoutResponse.of(payouts.retry(payoutId, body.reason(), reviewers.of(jwt, request))));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
