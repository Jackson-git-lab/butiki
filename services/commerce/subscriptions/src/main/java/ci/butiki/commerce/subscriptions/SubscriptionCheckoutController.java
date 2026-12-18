package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.subscriptions.SubscriptionRejectedException.Reason;
import ci.butiki.commerce.tenancy.ShopContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Abonnement")
class SubscriptionCheckoutController {

    /**
     * @param planCode offre affichée ; doit être celle de la boutique
     * @param expectedGrossAmount montant affiché au commerçant, frais compris
     */
    record CheckoutRequest(String planCode, Long expectedGrossAmount) {}

    private final SubscriptionPayments payments;

    SubscriptionCheckoutController(SubscriptionPayments payments) {
        this.payments = payments;
    }

    @PostMapping("/shops/{shopId}/subscription/checkout")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Payer l'abonnement",
            description = "Ouvre l'échéance à payer (ou rend celle qui est ouverte : une seule par boutique) et demande"
                    + " le paiement à Paiements. Le jeton rendu ouvre la page de paiement de Paiements. Chaque appel"
                    + " est sans danger : un paiement ouvert ou déjà fait n'est pas recréé. Réservé au propriétaire.")
    @ApiResponse(responseCode = "200", description = "L'échéance et le jeton de paiement")
    @ApiResponse(responseCode = "400", description = "subscription.checkout-invalid")
    @ApiResponse(responseCode = "404", description = "subscription.not-found")
    @ApiResponse(
            responseCode = "409",
            description = "subscription.amount-changed, subscription.payment-unavailable, subscription.not-due"
                    + " ou subscription.closed")
    CheckoutResponse checkout(@PathVariable UUID shopId, @RequestBody CheckoutRequest body) {
        if (body == null) {
            throw new SubscriptionRejectedException(Reason.CHECKOUT_INVALID);
        }
        return payments.checkout(ShopContext.require(), body.planCode(), body.expectedGrossAmount());
    }

    @GetMapping("/shops/{shopId}/subscription/checkout")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "État de la dernière échéance",
            description =
                    "La dernière échéance de la boutique : à payer, payée ou remplacée, avec le jeton de paiement."
                            + " Réservé au propriétaire.")
    @ApiResponse(responseCode = "200", description = "L'échéance")
    @ApiResponse(responseCode = "404", description = "subscription.no-checkout ou subscription.not-found")
    CheckoutResponse latest(@PathVariable UUID shopId) {
        return payments.latest(ShopContext.require())
                .orElseThrow(() -> new SubscriptionRejectedException(Reason.NO_CHECKOUT));
    }
}
