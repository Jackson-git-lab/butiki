package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.ShopCountries;
import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Catalogue de la boutique, pour le propriétaire et ses employés : l'accès à {@code /shops/{shopId}/…} est vérifié
 * avant d'arriver ici, et la boutique courante est posée.
 */
@StaffAccess(StaffPermission.CATALOG)
@RestController
@RequestMapping("/shops/{shopId}")
@Tag(name = "Catalogue")
class ProductController {

    private final ProductCatalog catalog;

    private final ProductReads reads;

    private final ShopCountries countries;

    ProductController(ProductCatalog catalog, ProductReads reads, ShopCountries countries) {
        this.catalog = catalog;
        this.reads = reads;
        this.countries = countries;
    }

    @GetMapping("/products")
    @Operation(
            summary = "Lister les produits",
            description = "Les plus récents d'abord. Sans statut : brouillons et produits en vente. q cherche dans le"
                    + " nom. 100 produits par page au plus.")
    ProductPage listProducts(
            @PathVariable UUID shopId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) ProductStatus status,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ProductPage.of(catalog.search(q, status, categoryId, page, size));
    }

    @PostMapping("/products")
    @Operation(summary = "Créer un produit", description = "En brouillon si aucun statut n'est donné.")
    @ApiResponse(responseCode = "201", description = "Produit créé")
    @ApiResponse(responseCode = "400", description = "product.invalid (champs dans fields) ou category.unknown")
    @ApiResponse(responseCode = "409", description = "catalog.quota-reached : plafond de produits de l'offre atteint")
    ResponseEntity<ProductResponse> createProduct(@PathVariable UUID shopId, @RequestBody ProductRequest body) {
        // La devise vient du pays de la boutique, lu avant la transaction du catalogue.
        Product product = catalog.create(body, countries.of(shopId).currency());
        return ResponseEntity.created(URI.create("/shops/" + shopId + "/products/" + product.getId()))
                .body(ProductResponse.of(product));
    }

    @GetMapping("/products/{productId}")
    @Operation(summary = "Lire un produit")
    @ApiResponse(responseCode = "404", description = "catalog.not-found")
    ProductResponse getProduct(@PathVariable UUID shopId, @PathVariable UUID productId) {
        return reads.get(shopId, productId);
    }

    @PutMapping("/products/{productId}")
    @Operation(
            summary = "Modifier un produit",
            description = "Remplace tout le contenu. Avec version, refusé (409 product.conflict) si le produit a"
                    + " changé depuis sa lecture.")
    @ApiResponse(responseCode = "409", description = "product.conflict, product.removed ou catalog.quota-reached")
    ProductResponse updateProduct(
            @PathVariable UUID shopId, @PathVariable UUID productId, @RequestBody ProductRequest body) {
        return ProductResponse.of(
                catalog.update(productId, body, countries.of(shopId).currency()));
    }

    @DeleteMapping("/products/{productId}")
    @Operation(
            summary = "Archiver un produit",
            description = "Le retire de la vente sans l'effacer : les commandes passées le référencent encore.")
    @ApiResponse(responseCode = "204", description = "Produit archivé")
    ResponseEntity<Void> archiveProduct(@PathVariable UUID shopId, @PathVariable UUID productId) {
        catalog.archive(productId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/categories")
    @Operation(summary = "Lister les catégories")
    List<CategoryResponse> listCategories(@PathVariable UUID shopId) {
        return catalog.categories().stream().map(CategoryResponse::of).toList();
    }

    @PostMapping("/categories")
    @Operation(summary = "Créer une catégorie")
    @ApiResponse(responseCode = "201", description = "Catégorie créée")
    @ApiResponse(responseCode = "409", description = "category.exists")
    ResponseEntity<CategoryResponse> createCategory(
            @PathVariable UUID shopId, @RequestBody CategoryResponse.Create body) {
        Category category = catalog.createCategory(body.name());
        return ResponseEntity.created(URI.create("/shops/" + shopId + "/categories/" + category.getId()))
                .body(CategoryResponse.of(category));
    }

    @DeleteMapping("/categories/{categoryId}")
    @Operation(summary = "Supprimer une catégorie", description = "Ses produits restent, sans catégorie.")
    @ApiResponse(responseCode = "204", description = "Catégorie supprimée")
    ResponseEntity<Void> deleteCategory(@PathVariable UUID shopId, @PathVariable UUID categoryId) {
        catalog.deleteCategory(categoryId);
        return ResponseEntity.noContent().build();
    }
}
