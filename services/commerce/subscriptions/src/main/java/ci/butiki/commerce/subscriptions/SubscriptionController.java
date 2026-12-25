package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.ShopContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Abonnement")
class SubscriptionController {

    private final SubscriptionViews views;

    SubscriptionController(SubscriptionViews views) {
        this.views = views;
    }

    @GetMapping("/shops/{shopId}/subscription")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Abonnement de la boutique",
            description = "Statut, offre, dates, échéance ouverte, possibilité de payer en ligne, produits utilisés"
                    + " et plafonds. Réservé au propriétaire.")
    @ApiResponse(responseCode = "200", description = "L'abonnement")
    @ApiResponse(responseCode = "403", description = "auth.forbidden : le jeton ne donne pas accès à cette boutique")
    @ApiResponse(responseCode = "404", description = "subscription.not-found")
    SubscriptionResponse get(@PathVariable UUID shopId) {
        return views.of(ShopContext.require());
    }
}
