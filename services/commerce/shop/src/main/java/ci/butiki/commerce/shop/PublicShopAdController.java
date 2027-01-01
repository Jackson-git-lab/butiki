package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Publicités affichées par la vitrine, sans connexion. */
@RestController
@Tag(name = "Vitrine")
class PublicShopAdController {

    private final ShopDirectory directory;
    private final ShopAds ads;

    PublicShopAdController(ShopDirectory directory, ShopAds ads) {
        this.directory = directory;
        this.ads = ads;
    }

    @GetMapping("/public/shops/{slug}/ads")
    @Operation(
            summary = "Publicités de la boutique",
            description = "Sans connexion. Seulement ce qui est affiché et pas terminé, dans le fuseau du pays.")
    @ApiResponse(responseCode = "200", description = "Bannières, emplacements, bandeau et vente flash")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue ou pas en ligne")
    ResponseEntity<PublicAdsResponse> publicAds(@PathVariable String slug) {
        return directory
                .publishedShopId(slug)
                .map(shopId -> ShopContext.run(shopId, ads::published))
                .map(body -> ResponseEntity.ok()
                        .cacheControl(
                                CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic())
                        .body(body))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
