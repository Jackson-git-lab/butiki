package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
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
                    + " d'abord ; avec q, les plus pertinents (sans accents, début de mot, fautes de frappe). Avec promo,"
                    + " seulement les produits au prix barré ; q et categoryId sont alors ignorés.")
    @ApiResponse(responseCode = "200", description = "Une page de produits")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue ou pas encore en ligne")
    ResponseEntity<PublicProductPage> publicProducts(
            @PathVariable String slug,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "24") int size,
            @RequestParam(defaultValue = "false") boolean promo) {
        return directory
                .publishedShopId(slug)
                .map(shopId -> ShopContext.run(
                        shopId,
                        () -> PublicProductPage.of(
                                promo
                                        ? catalog.promotions(page, size)
                                        : catalog.searchOnSale(q, categoryId, page, size))))
                .map(PublicProductController::cached)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/public/shops/{slug}/products/{productId}")
    @Operation(summary = "Fiche produit", description = "Sans connexion. Seulement un produit en vente.")
    @ApiResponse(responseCode = "200", description = "Le produit et ses déclinaisons")
    @ApiResponse(responseCode = "404", description = "Boutique pas en ligne, ou produit absent ou retiré de la vente")
    ResponseEntity<PublicProductDetail> publicProduct(@PathVariable String slug, @PathVariable UUID productId) {
        return directory
                .publishedShopId(slug)
                .flatMap(shopId -> ShopContext.run(shopId, () -> {
                    try {
                        return Optional.of(PublicProductDetail.of(catalog.getOnSale(productId)));
                    } catch (CatalogRejectedException e) {
                        return Optional.<PublicProductDetail>empty();
                    }
                }))
                .map(PublicProductController::cached)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/public/shops/{slug}/categories")
    @Operation(summary = "Catégories de la boutique", description = "Sans connexion, dans l'ordre choisi.")
    @ApiResponse(responseCode = "200", description = "Les catégories")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue ou pas encore en ligne")
    ResponseEntity<List<CategoryResponse>> publicCategories(@PathVariable String slug) {
        return directory
                .publishedShopId(slug)
                .map(shopId -> ShopContext.run(
                        shopId,
                        () -> catalog.categories().stream()
                                .map(CategoryResponse::of)
                                .toList()))
                .map(PublicProductController::cached)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** 60 s, comme la régénération des pages de la vitrine. */
    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic())
                .body(body);
    }
}
