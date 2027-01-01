package ci.butiki.commerce.orders;

import ci.butiki.security.ResourceServerAutoConfiguration;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Le compte d'un acheteur dans une boutique : ses commandes et les adresses qu'il y a saisies. */
@RestController
@Tag(name = "Compte acheteur")
class BuyerOrderController {

    private final BuyerOrders orders;

    BuyerOrderController(BuyerOrders orders) {
        this.orders = orders;
    }

    @GetMapping("/orders/mine")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            operationId = "listBuyerOrders",
            summary = "Mes commandes dans une boutique",
            description = "Seulement les commandes passées avec ce compte, 10 par page, les plus récentes d'abord. Les"
                    + " commandes passées en invité n'y sont pas.")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "mfa.required")
    @ApiResponse(responseCode = "404", description = "shop.not-found")
    ResponseEntity<BuyerOrderPage> list(
            @RequestParam String shop, @RequestParam(defaultValue = "0") int page, @AuthenticationPrincipal Jwt jwt) {
        return noStore(orders.list(account(jwt), shop, page));
    }

    @GetMapping("/orders/mine/{orderId}")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(operationId = "getBuyerOrder", summary = "Détail d'une de mes commandes")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "mfa.required")
    @ApiResponse(responseCode = "404", description = "order.not-found (aussi pour la commande d'un autre compte)")
    ResponseEntity<PlacedOrderResponse> detail(
            @PathVariable UUID orderId, @RequestParam String shop, @AuthenticationPrincipal Jwt jwt) {
        return noStore(orders.detail(account(jwt), shop, orderId));
    }

    @GetMapping("/orders/mine/addresses")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(
            operationId = "listBuyerAddresses",
            summary = "Mes adresses de livraison",
            description = "Les 5 dernières adresses distinctes saisies sur les commandes de ce compte dans la boutique."
                    + " Les adresses de la fiche client ne sont jamais renvoyées.")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "mfa.required")
    @ApiResponse(responseCode = "404", description = "shop.not-found")
    ResponseEntity<List<BuyerAddress>> addresses(@RequestParam String shop, @AuthenticationPrincipal Jwt jwt) {
        return noStore(orders.addresses(account(jwt), shop));
    }

    private static UUID account(Jwt jwt) {
        if (Boolean.TRUE.equals(jwt.getClaimAsBoolean(ResourceServerAutoConfiguration.MFA_PENDING))) {
            throw new BuyerSecondFactorException();
        }
        return UUID.fromString(jwt.getSubject());
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
