package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.AdTargets;
import ci.butiki.commerce.tenancy.ShopContext;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Ce que les publicités de la boutique peuvent cibler. Les lectures restent dans la boutique courante. */
@Component
class CatalogAdTargets implements AdTargets {

    private final CategoryRepository categories;
    private final ProductRepository products;

    CatalogAdTargets(CategoryRepository categories, ProductRepository products) {
        this.categories = categories;
        this.products = products;
    }

    @Override
    public boolean hasCategory(UUID categoryId) {
        return categories.existsById(key(categoryId));
    }

    @Override
    public boolean hasProduct(UUID productId) {
        return products.existsById(key(productId));
    }

    @Override
    public boolean isOnSale(UUID productId) {
        return products.findById(key(productId))
                .filter(product -> product.getStatus() == ProductStatus.ACTIVE)
                .isPresent();
    }

    private static ShopScopedId key(UUID id) {
        return new ShopScopedId(ShopContext.require(), id);
    }
}
