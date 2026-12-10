package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Produits en vente d'une boutique en ligne, sans connexion, pour la vitrine. */
@RestController
@Tag(name = "Vitrine")
class PublicProductController {

    private final ShopDirectory directory;
    private final ProductCatalog catalog;

    PublicProductController(ShopDirectory directory, ProductCatalog catalog) {
        this.directory = directory;
        this.catalog = catalog;
    }

    @GetMapping("/public/shops/{slug}/products")
    @Operation(
            summary = "Produits en vente",
            description = "Sans connexion. Seulement les produits en vente d'une boutique en ligne, les plus récents"
                    + " d'abord.")
    @ApiResponse(responseCode = "200", description = "Une page de produits")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue ou pas encore en ligne")
    ResponseEntity<PublicProductPage> publicProducts(
            @PathVariable String slug,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "24") int size) {
        return directory
                .publishedShopId(slug)
                .map(shopId -> ShopContext.run(
                        shopId,
                        () -> PublicProductPage.of(catalog.search(null, ProductStatus.ACTIVE, categoryId, page, size))))
                .map(body -> ResponseEntity.ok()
                        .cacheControl(
                                CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic())
                        .body(body))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
