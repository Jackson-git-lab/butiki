package ci.butiki.commerce.catalog;

import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Deux requêtes agrégées (total, puis les premiers produits) : aucun produit n'est chargé en entier. */
@Service
class CatalogLowStock implements LowStockAlerts {

    private final ProductRepository products;
    private final CatalogProperties properties;

    CatalogLowStock(ProductRepository products, CatalogProperties properties) {
        this.products = products;
        this.properties = properties;
    }

    @Override
    @Transactional(readOnly = true)
    public LowStock lowStock(int limit) {
        int fallback = properties.lowStockThreshold();
        long total = products.countLowStock(fallback);
        if (total == 0 || limit <= 0) {
            return new LowStock(total, List.of());
        }
        return new LowStock(total, products.findLowStock(fallback, PageRequest.of(0, limit)));
    }
}
