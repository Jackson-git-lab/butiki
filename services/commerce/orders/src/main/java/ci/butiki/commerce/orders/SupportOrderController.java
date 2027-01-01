package ci.butiki.commerce.orders;

import ci.butiki.commerce.orders.SupportOrderViews.SupportOrderDetail;
import ci.butiki.commerce.orders.SupportOrderViews.SupportOrderList;
import ci.butiki.commerce.orders.SupportOrderViews.SupportOrderSearch;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Commandes vues par le support. La recherche est un POST pour que le numéro de téléphone ne figure dans aucune
 * adresse ni journal d'accès ; elle ne modifie aucune commande.
 */
@RestController
@Tag(name = "Support")
@RequestMapping("/admin/orders")
@PreAuthorize("@platformAccess.staff()")
class SupportOrderController {

    private final SupportOrders orders;

    SupportOrderController(SupportOrders orders) {
        this.orders = orders;
    }

    @PostMapping("/search")
    @Operation(
            summary = "Rechercher des commandes",
            description = "SUPPORT ou ADMIN, en lecture seule. Par téléphone complet, par boutique et numéro de"
                    + " commande, ou les dernières commandes d'une boutique ; 50 résultats et 90 jours au plus. Le"
                    + " téléphone du client est masqué. Chaque recherche est journalisée.")
    @ApiResponse(responseCode = "200", description = "Les commandes trouvées")
    @ApiResponse(responseCode = "400", description = "admin.invalid-search")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    ResponseEntity<SupportOrderList> searchSupportOrders(
            @RequestBody SupportOrderSearch body, @AuthenticationPrincipal Jwt jwt) {
        return noStore(orders.search(body, UUID.fromString(jwt.getSubject())));
    }

    @GetMapping("/{shopId}/{orderId}")
    @Operation(
            summary = "Voir une commande",
            description = "SUPPORT ou ADMIN, en lecture seule. Statuts, articles, montants, commune, nom et téléphone"
                    + " masqué. Chaque lecture est journalisée.")
    @ApiResponse(responseCode = "200", description = "La commande")
    @ApiResponse(responseCode = "403", description = "auth.forbidden")
    @ApiResponse(responseCode = "404", description = "order.not-found")
    ResponseEntity<SupportOrderDetail> readSupportOrder(
            @PathVariable UUID shopId, @PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt) {
        return noStore(orders.read(shopId, orderId, UUID.fromString(jwt.getSubject())));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
