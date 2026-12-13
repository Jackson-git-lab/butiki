package ci.butiki.payments.payout;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Reversements")
@RequestMapping("/shops/{shopId}/payouts")
@PreAuthorize("@shopAccess.owns(#shopId)")
class PayoutController {

    private final Payouts payouts;

    PayoutController(Payouts payouts) {
        this.payouts = payouts;
    }

    @GetMapping
    @Operation(summary = "Lister ses reversements", description = "Les 100 derniers, du plus récent au plus ancien.")
    @ApiResponse(responseCode = "200", description = "Reversements de la boutique")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    List<PayoutResponse> list(@PathVariable UUID shopId) {
        return payouts.list(shopId).stream().map(PayoutResponse::of).toList();
    }

    @PostMapping("/{payoutId}/retry")
    @Operation(
            summary = "Relancer un reversement bloqué",
            description = "Une fois la cause corrigée. L'envoi suit dans les secondes, vers le contact Wave"
                    + " enregistré de la boutique.")
    @ApiResponse(responseCode = "200", description = "Reversement remis en attente")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    @ApiResponse(responseCode = "404", description = "payout.not-found")
    @ApiResponse(
            responseCode = "409",
            description = "payout.not-retryable : il n'est pas bloqué, ou attend une vérification de l'équipe")
    ResponseEntity<PayoutResponse> retry(@PathVariable UUID shopId, @PathVariable UUID payoutId) {
        return payouts.retry(shopId, payoutId)
                .map(payout -> ResponseEntity.ok(PayoutResponse.of(payout)))
                .orElseThrow(NotFoundException::new);
    }

    static class NotFoundException extends RuntimeException {}
}
