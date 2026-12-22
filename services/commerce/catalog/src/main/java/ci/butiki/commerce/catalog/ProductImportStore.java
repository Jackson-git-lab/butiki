package ci.butiki.commerce.catalog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Currency;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Accès à la base pour l'import, en transactions courtes : une lecture, puis une écriture par groupe de produits. Un groupe
 * qui échoue n'écrit rien ; les groupes déjà validés restent, et rejouer le fichier les retrouve par leur SKU.
 */
@Service
class ProductImportStore {

    private static final int LOOKUP_CHUNK = 500;

    private final ProductRepository products;
    private final ProductCatalog catalog;

    ProductImportStore(ProductRepository products, ProductCatalog catalog) {
        this.products = products;
        this.catalog = catalog;
    }

    /** Un produit déjà en boutique, repéré par son SKU. */
    record Existing(UUID id, ProductRequest content) {}

    /** Les produits de la boutique courante portant ces SKU (en minuscules), par SKU en minuscules. */
    @Transactional(readOnly = true)
    Map<String, Existing> existing(Collection<String> skusLower) {
        var found = new HashMap<String, Existing>();
        var all = new ArrayList<>(skusLower);
        for (int from = 0; from < all.size(); from += LOOKUP_CHUNK) {
            var chunk = all.subList(from, Math.min(all.size(), from + LOOKUP_CHUNK));
            for (Product p : products.findAllBySkuLowerIn(chunk)) {
                found.put(p.getSku().toLowerCase(Locale.ROOT), new Existing(p.getId(), ImportMerge.current(p)));
            }
        }
        return found;
    }

    /** Catégories de la boutique, par nom en minuscules. */
    @Transactional(readOnly = true)
    Map<String, UUID> categories() {
        var byName = new LinkedHashMap<String, UUID>();
        for (Category c : catalog.categories()) {
            byName.put(c.getName().toLowerCase(Locale.ROOT), c.getId());
        }
        return byName;
    }

    /**
     * @param created SKU (en minuscules) des produits créés ; les autres ont été mis à jour
     * @param newCategories catégories créées, par nom en minuscules
     */
    record BatchResult(List<String> created, Map<String, UUID> newCategories) {}

    /** Écrit un groupe de produits dans une seule transaction. */
    @Transactional
    BatchResult write(
            List<ImportPlan.Product> batch,
            Map<String, UUID> categories,
            Currency currency,
            Map<String, List<ProductImage>> images) {
        var known = new HashMap<>(categories);
        var newCategories = new LinkedHashMap<String, UUID>();
        var created = new ArrayList<String>();
        var current = new HashMap<String, Product>();
        for (Product p : products.findAllBySkuLowerIn(
                batch.stream().map(l -> l.sku().toLowerCase(Locale.ROOT)).toList())) {
            current.put(p.getSku().toLowerCase(Locale.ROOT), p);
        }
        for (ImportPlan.Product line : batch) {
            String key = line.sku().toLowerCase(Locale.ROOT);
            UUID categoryId = null;
            if (line.categoryName() != null) {
                String categoryKey = line.categoryName().toLowerCase(Locale.ROOT);
                categoryId = known.get(categoryKey);
                if (categoryId == null) {
                    categoryId = catalog.createCategory(line.categoryName()).getId();
                    known.put(categoryKey, categoryId);
                    newCategories.put(categoryKey, categoryId);
                }
            }
            Product existing = current.get(key);
            if (existing == null) {
                catalog.create(line.sku(), ImportMerge.merge(null, line, categoryId, images.get(key)), currency);
                created.add(key);
            } else {
                catalog.update(
                        existing.getId(),
                        ImportMerge.merge(ImportMerge.current(existing), line, categoryId, images.get(key)),
                        currency);
            }
        }
        return new BatchResult(created, newCategories);
    }

    int remainingProducts() {
        return catalog.remainingProducts();
    }
}
