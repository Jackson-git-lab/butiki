package ci.butiki.payments.refund;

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
@Tag(name = "Remboursements")
@RequestMapping("/shops/{shopId}/refunds")
@PreAuthorize("@shopAccess.owns(#shopId)")
class RefundController {

    private final Refunds refunds;

    RefundController(Refunds refunds) {
        this.refunds = refunds;
    }

    @GetMapping
    @Operation(summary = "Lister ses remboursements", description = "Les 100 derniers, du plus récent au plus ancien.")
    @ApiResponse(responseCode = "200", description = "Remboursements de la boutique")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    List<RefundResponse> list(@PathVariable UUID shopId) {
        return refunds.list(shopId).stream().map(RefundResponse::of).toList();
    }

    @PostMapping("/{refundId}/retry")
    @Operation(
            summary = "Relancer un remboursement bloqué",
            description = "Une fois la cause corrigée (compte prêt, solde suffisant). L'envoi suit dans les secondes,"
                    + " vers le numéro du payeur seulement.")
    @ApiResponse(responseCode = "200", description = "Remboursement remis en attente")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    @ApiResponse(responseCode = "404", description = "refund.not-found")
    @ApiResponse(
            responseCode = "409",
            description = "refund.not-retryable : il n'est pas bloqué, ou la cause ne se corrige pas par une relance")
    ResponseEntity<RefundResponse> retry(@PathVariable UUID shopId, @PathVariable UUID refundId) {
        return refunds.retry(shopId, refundId)
                .map(refund -> ResponseEntity.ok(RefundResponse.of(refund)))
                .orElseThrow(NotFoundException::new);
    }

    static class NotFoundException extends RuntimeException {}
}
