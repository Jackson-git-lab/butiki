package ci.butiki.commerce.catalog;

import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

/**
 * Lecture d'un produit, avec cache-aside : la réponse est cherchée dans Valkey, sinon lue en base puis gardée
 * 10 minutes. {@link CatalogCacheEviction} la retire dès qu'un produit change.
 */
@Service
class ProductReads {

    static final String CACHE = "catalog.product";

    private final ProductCatalog catalog;

    ProductReads(ProductCatalog catalog) {
        this.catalog = catalog;
    }

    /** {@code shopId} est la boutique courante, déjà vérifiée par l'intercepteur de requêtes. */
    @Cacheable(cacheNames = CACHE, key = "#shopId + ':' + #productId")
    public ProductResponse get(UUID shopId, UUID productId) {
        return ProductResponse.of(catalog.get(productId));
    }

    static String key(UUID shopId, UUID productId) {
        return shopId + ":" + productId;
    }
}
