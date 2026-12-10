package ci.butiki.commerce.catalog;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Contenu d'un produit, à la création comme à la modification (remplacement complet).
 *
 * @param priceAmount prix en unités entières de la devise (FCFA : pas de centimes)
 * @param compareAtAmount prix barré, supérieur au prix ; facultatif
 * @param currency code ISO 4217, {@code XOF} si absent
 * @param attributes caractéristiques libres : « Matière » → « Wax »
 * @param stockQuantity stock d'un produit sans variantes ; ignoré s'il en a
 * @param images photos dans l'ordre d'affichage, la première est la principale ; 8 au plus
 * @param version version lue, pour refuser d'écraser une modification faite entre-temps ; facultative
 */
public record ProductRequest(
        @Schema(example = "Robe en wax", requiredMode = Schema.RequiredMode.REQUIRED)
        String name,

        String description,

        @Schema(example = "15000", requiredMode = Schema.RequiredMode.REQUIRED)
        Long priceAmount,

        @Schema(example = "18000") Long compareAtAmount,
        @Schema(example = "XOF") String currency,
        ProductStatus status,
        UUID categoryId,
        Map<String, String> attributes,
        Integer stockQuantity,
        Integer lowStockThreshold,
        List<VariantRequest> variants,
        List<ProductImage> images,
        Long version) {

    /** Une déclinaison. Sans {@code id}, elle est nouvelle. */
    public record VariantRequest(
            UUID id,

            @Schema(example = "{\"Taille\":\"M\",\"Couleur\":\"Rouge\"}")
            Map<String, String> options,

            String sku,
            Long priceAmount,
            Integer stockQuantity) {}

    static final long MAX_AMOUNT = 1_000_000_000_000L;
    static final int MAX_VARIANTS = 100;
    static final int MAX_ATTRIBUTES = 30;
    private static final Pattern CURRENCY = Pattern.compile("^[A-Z]{3}$");

    String trimmedName() {
        return name == null ? "" : name.strip();
    }

    /** Champs invalides, dans l'ordre du formulaire ; vide si tout va bien. */
    List<String> invalidFields() {
        var invalid = new ArrayList<String>();
        int nameLength = trimmedName().length();
        if (nameLength < 2 || nameLength > 120) {
            invalid.add("name");
        }
        if (description != null && description.length() > 5000) {
            invalid.add("description");
        }
        if (priceAmount == null || priceAmount <= 0 || priceAmount > MAX_AMOUNT) {
            invalid.add("priceAmount");
        }
        if (compareAtAmount != null
                && (priceAmount == null || compareAtAmount <= priceAmount || compareAtAmount > MAX_AMOUNT)) {
            invalid.add("compareAtAmount");
        }
        if (currency != null && !CURRENCY.matcher(currency).matches()) {
            invalid.add("currency");
        }
        if (attributes != null && (attributes.size() > MAX_ATTRIBUTES || !validMap(attributes, 60, 500))) {
            invalid.add("attributes");
        }
        if (stockQuantity != null && stockQuantity < 0) {
            invalid.add("stockQuantity");
        }
        if (lowStockThreshold != null && lowStockThreshold < 0) {
            invalid.add("lowStockThreshold");
        }
        if (images != null
                && (images.size() > ProductImage.MAX
                        || !images.stream().allMatch(i -> i != null && i.valid())
                        || images.stream().map(ProductImage::mediaId).distinct().count() != images.size())) {
            invalid.add("images");
        }
        if (variants != null
                && (variants.size() > MAX_VARIANTS || !variants.stream().allMatch(this::validVariant))) {
            invalid.add("variants");
        }
        return invalid;
    }

    private boolean validVariant(VariantRequest v) {
        return v != null
                && v.options() != null
                && !v.options().isEmpty()
                && v.options().size() <= 5
                && validMap(v.options(), 40, 60)
                && (v.sku() == null || v.sku().length() <= 64)
                && (v.priceAmount() == null || (v.priceAmount() > 0 && v.priceAmount() <= MAX_AMOUNT))
                && (v.stockQuantity() == null || v.stockQuantity() >= 0);
    }

    private static boolean validMap(Map<String, String> map, int maxKey, int maxValue) {
        return map.entrySet().stream()
                .allMatch(e -> e.getKey() != null
                        && !e.getKey().isBlank()
                        && e.getKey().length() <= maxKey
                        && e.getValue() != null
                        && !e.getValue().isBlank()
                        && e.getValue().length() <= maxValue);
    }
}
