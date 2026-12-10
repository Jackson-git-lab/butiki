package ci.butiki.commerce.shop;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Lecture sans connexion, pour la vitrine (rendue côté serveur). */
@RestController
@Tag(name = "Vitrine")
class PublicShopController {

    private final PublicShops shops;

    PublicShopController(PublicShops shops) {
        this.shops = shops;
    }

    @GetMapping("/public/shops/{slug}")
    @Operation(
            summary = "Boutique par son adresse",
            description = "Sans connexion. Une boutique pas encore en ligne est renvoyée avec published = false.")
    @ApiResponse(responseCode = "200", description = "La boutique")
    @ApiResponse(responseCode = "404", description = "Aucune boutique à cette adresse")
    ResponseEntity<PublicShopResponse> publicShop(@PathVariable String slug) {
        return shops.bySlug(slug)
                .map(shop -> ResponseEntity.ok()
                        .cacheControl(
                                CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic())
                        .body(shop))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
