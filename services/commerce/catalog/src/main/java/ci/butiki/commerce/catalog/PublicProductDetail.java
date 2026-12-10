package ci.butiki.commerce.catalog;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Fiche produit de la vitrine : la carte, plus la description complète, les caractéristiques et les
 * déclinaisons (prix et disponibilité de chacune, jamais la quantité exacte).
 */
record PublicProductDetail(PublicProduct product, Map<String, String> attributes, List<PublicVariant> variants) {

    /** @param priceAmount prix de la déclinaison, ou celui du produit */
    record PublicVariant(UUID id, Map<String, String> options, long priceAmount, boolean inStock) {}

    static PublicProductDetail of(Product p) {
        return new PublicProductDetail(
                PublicProduct.of(p),
                p.getAttributes(),
                p.getVariants().stream()
                        .map(v -> new PublicVariant(
                                v.getId(),
                                v.getOptions(),
                                v.getPriceAmount() == null ? p.getPriceAmount() : v.getPriceAmount(),
                                v.getStockQuantity() > 0))
                        .toList());
    }
}
