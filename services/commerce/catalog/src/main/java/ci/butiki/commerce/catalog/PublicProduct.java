package ci.butiki.commerce.catalog;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Un produit tel que la vitrine le montre : sans quantités exactes ni version.
 *
 * @param inStock au moins un article disponible
 * @param lowStock bientôt épuisé (seuil réglé par le commerçant)
 * @param options options proposées au client : « Taille » → [« M », « L »]
 */
record PublicProduct(
        UUID id,
        String name,
        String description,
        long priceAmount,
        Long compareAtAmount,
        String currency,
        UUID categoryId,
        List<ProductImage> images,
        Map<String, List<String>> options,
        boolean inStock,
        boolean lowStock) {

    static PublicProduct of(Product p) {
        var options = new java.util.LinkedHashMap<String, List<String>>();
        for (var variant : p.getVariants()) {
            variant.getOptions().forEach((name, value) -> {
                var values = options.computeIfAbsent(name, n -> new java.util.ArrayList<>());
                if (!values.contains(value)) {
                    values.add(value);
                }
            });
        }
        return new PublicProduct(
                p.getId(),
                p.getName(),
                p.getDescription(),
                p.getPriceAmount(),
                p.getCompareAtAmount(),
                p.getCurrency(),
                p.getCategoryId(),
                p.getImages(),
                options,
                p.getStockQuantity() > 0,
                p.isLowStock());
    }
}
