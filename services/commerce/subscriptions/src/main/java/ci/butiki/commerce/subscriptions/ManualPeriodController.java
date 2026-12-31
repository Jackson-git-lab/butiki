package ci.butiki.commerce.subscriptions;

import ci.butiki.security.RecentAuth;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Abonnement")
class ManualPeriodController {

    /**
     * @param amount montant reçu hors ligne, en unités mineures de la devise de la boutique
     * @param note référence du paiement (facultative, 200 caractères au plus)
     */
    record ManualPeriodRequest(Long amount, String note) {}

    record ManualPeriodResponse(SubscriptionStatus status, Instant currentPeriodStart, Instant currentPeriodEnd) {}

    private final Subscriptions subscriptions;

    ManualPeriodController(Subscriptions subscriptions) {
        this.subscriptions = subscriptions;
    }

    @PostMapping("/admin/shops/{shopId}/subscription/manual-period")
    @PreAuthorize("@platformAccess.admin()")
    @RecentAuth
    @Operation(
            summary = "Enregistrer une période payée hors ligne",
            description =
                    "ADMIN seulement, avec une authentification de moins de 10 minutes : pays sans paiement en"
                            + " ligne, ou incident. La période est payée tout de suite, sans frais de paiement ; la boutique redevient publiable et sa pause est levée.")
    @ApiResponse(responseCode = "200", description = "Nouvelle période")
    @ApiResponse(responseCode = "400", description = "subscription.manual-period-invalid")
    @ApiResponse(responseCode = "403", description = "auth.forbidden, auth.reauthentication-required")
    @ApiResponse(responseCode = "404", description = "subscription.not-found")
    @ApiResponse(responseCode = "409", description = "subscription.closed")
    ManualPeriodResponse activate(
            @PathVariable UUID shopId, @RequestBody ManualPeriodRequest body, @AuthenticationPrincipal Jwt jwt) {
        if (body == null || body.amount() == null) {
            throw new SubscriptionRejectedException(SubscriptionRejectedException.Reason.INVALID_MANUAL_PERIOD);
        }
        Subscription s = subscriptions.activateManually(shopId, body.amount(), body.note(), jwt.getSubject());
        return new ManualPeriodResponse(s.status, s.currentPeriodStart, s.currentPeriodEnd);
    }
}
