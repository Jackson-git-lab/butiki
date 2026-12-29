package ci.butiki.commerce.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Ce que les autres modules (panier, commandes) peuvent savoir d'un produit en vente : prix et stock à jour,
 * dans la boutique courante. Les produits en brouillon, archivés ou absents ne sont pas renvoyés.
 */
public interface ProductOffers {

    /** Les produits en vente parmi {@code productIds}, par identifiant. */
    Map<UUID, Offer> offers(Collection<UUID> productIds);

    /** Ceux de {@code productIds} qui sont au catalogue de la boutique, en vente ou non (brouillons, archivés). */
    Set<UUID> existing(Collection<UUID> productIds);

    /**
     * @param imageUrl première photo, ou {@code null}
     * @param variants déclinaisons ; vide pour un produit simple, dont le stock est {@code stockQuantity}
     */
    record Offer(
            UUID productId,
            String name,
            String imageUrl,
            long priceAmount,
            String currency,
            int stockQuantity,
            List<VariantOffer> variants) {

        /** La déclinaison demandée ; {@code null} pour un produit simple. Vide si elle n'existe plus. */
        public java.util.Optional<VariantOffer> variant(UUID variantId) {
            return variants.stream().filter(v -> v.id().equals(variantId)).findFirst();
        }
    }

    /** @param label valeurs des options, « M / Rouge » */
    record VariantOffer(UUID id, String label, long priceAmount, int stockQuantity) {}
}
