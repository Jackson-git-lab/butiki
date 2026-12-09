package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Boutique")
class ShopController {

    private final ShopRepository shops;

    ShopController(ShopRepository shops) {
        this.shops = shops;
    }

    @GetMapping("/shops/{shopId}")
    @Operation(summary = "Lire sa boutique", description = "Réservé au propriétaire et aux employés de la boutique.")
    @ApiResponse(responseCode = "200", description = "La boutique")
    @ApiResponse(responseCode = "403", description = "auth.forbidden : le jeton ne donne pas accès à cette boutique")
    ResponseEntity<ShopResponse> get(@PathVariable UUID shopId) {
        // shopId est déjà la boutique courante (vérifiée par ShopRequestInterceptor) : le repository ne voit qu'elle.
        return shops.findById(ShopContext.require())
                .map(ShopResponse::of)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
