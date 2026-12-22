package ci.butiki.commerce.catalog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Contenu d'un produit d'après une ligne d'import. Le fichier ne parle ni des photos, ni du statut, ni du prix barré,
 * ni des caractéristiques : un produit existant les garde ; une cellule vide laisse aussi la valeur existante.
 */
final class ImportMerge {

    private ImportMerge() {}

    /** Le produit tel qu'il est, sous la forme d'une demande, pour le comparer à ce que dit le fichier. */
    static ProductRequest current(Product p) {
        return new ProductRequest(
                p.getName(),
                p.getDescription(),
                p.getPriceAmount(),
                p.getCompareAtAmount(),
                p.getCurrency(),
                p.getStatus(),
                p.getCategoryId(),
                p.getAttributes(),
                p.getStockQuantity(),
                p.getLowStockThreshold(),
                p.getVariants().stream()
                        .map(v -> new ProductRequest.VariantRequest(
                                v.getId(), v.getOptions(), v.getSku(), v.getPriceAmount(), v.getStockQuantity()))
                        .toList(),
                p.getImages(),
                null);
    }

    /**
     * @param existing le produit de même SKU, ou {@code null} pour un nouveau produit (en brouillon)
     * @param categoryId catégorie du fichier, déjà résolue ; {@code null} : celle du produit, s'il existe
     */
    static ProductRequest merge(ProductRequest existing, ImportPlan.Product line, UUID categoryId) {
        return merge(existing, line, categoryId, null);
    }

    /** @param imported images téléchargées pour ce produit : si elles existent, elles remplacent les photos actuelles */
    static ProductRequest merge(
            ProductRequest existing, ImportPlan.Product line, UUID categoryId, List<ProductImage> imported) {
        boolean update = existing != null;
        var variants = new ArrayList<ProductRequest.VariantRequest>();
        Map<Map<String, String>, ProductRequest.VariantRequest> byOptions = new HashMap<>();
        if (update && existing.variants() != null) {
            existing.variants().forEach(v -> byOptions.put(v.options(), v));
        }
        for (ImportPlan.Variant v : line.variants()) {
            var match = byOptions.get(v.options());
            variants.add(new ProductRequest.VariantRequest(
                    match == null ? null : match.id(),
                    v.options(),
                    match == null ? null : match.sku(),
                    v.price(),
                    v.stock()));
        }
        Long compareAt = update && existing.compareAtAmount() != null && existing.compareAtAmount() > line.price()
                ? existing.compareAtAmount()
                : null;
        Integer stock = line.stock() != null ? line.stock() : update ? existing.stockQuantity() : Integer.valueOf(0);
        return new ProductRequest(
                line.name(),
                line.description() != null ? line.description() : update ? existing.description() : null,
                line.price(),
                compareAt,
                null,
                update ? existing.status() : ProductStatus.DRAFT,
                line.categoryName() != null ? categoryId : update ? existing.categoryId() : null,
                update ? existing.attributes() : null,
                stock,
                update ? existing.lowStockThreshold() : null,
                variants,
                imported != null && !imported.isEmpty() ? imported : update ? existing.images() : null,
                null);
    }

    /** Le produit change-t-il ? Les identifiants et références des variantes ne comptent pas. */
    static boolean sameContent(ProductRequest a, ProductRequest b) {
        return Objects.equals(a.trimmedName(), b.trimmedName())
                && Objects.equals(blankToNull(a.description()), blankToNull(b.description()))
                && Objects.equals(a.priceAmount(), b.priceAmount())
                && Objects.equals(a.compareAtAmount(), b.compareAtAmount())
                && Objects.equals(a.status(), b.status())
                && Objects.equals(a.categoryId(), b.categoryId())
                && variantKeys(a).equals(variantKeys(b))
                && (!variantKeys(a).isEmpty() || Objects.equals(stock(a), stock(b)));
    }

    private record VariantKey(Map<String, String> options, Long price, int stock) {}

    private static Map<Map<String, String>, VariantKey> variantKeys(ProductRequest r) {
        if (r.variants() == null) {
            return Map.of();
        }
        return r.variants().stream()
                .map(v ->
                        new VariantKey(v.options(), v.priceAmount(), v.stockQuantity() == null ? 0 : v.stockQuantity()))
                .collect(Collectors.toMap(VariantKey::options, k -> k, (x, y) -> x));
    }

    private static int stock(ProductRequest r) {
        return r.stockQuantity() == null ? 0 : r.stockQuantity();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
