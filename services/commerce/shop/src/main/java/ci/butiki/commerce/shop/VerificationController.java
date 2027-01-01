package ci.butiki.commerce.shop;

import ci.butiki.commerce.shop.VerificationViews.VerificationResponse;
import ci.butiki.commerce.tenancy.ShopContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** La vérification du vendeur, pour le propriétaire de la boutique. */
@RestController
@Tag(name = "Boutique")
class VerificationController {

    private final IdentityVerifications verifications;

    VerificationController(IdentityVerifications verifications) {
        this.verifications = verifications;
    }

    @GetMapping("/shops/{shopId}/verification")
    @PreAuthorize("@shopAccess.owns(#shopId)")
    @Operation(
            summary = "Où en est la vérification du vendeur",
            description = "Réservé au propriétaire. L'identité est vérifiée par Jèko à l'ouverture du paiement en"
                    + " ligne ; le détail d'un refus est dans le compte de paiement.")
    @ApiResponse(responseCode = "200", description = "L'état et le badge")
    VerificationResponse verification(@PathVariable UUID shopId) {
        return verifications.view(ShopContext.require());
    }
}
