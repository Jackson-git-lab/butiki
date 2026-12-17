package ci.butiki.commerce.tenancy;

import java.util.UUID;

/** Produits d'une boutique pour les autres modules (implémenté par le catalogue). */
public interface CatalogUsage {

    /** À appeler dans la boutique courante. */
    ProductUsage products(UUID shopId);

    /**
     * @param used produits comptés dans le plafond (brouillons et en vente)
     * @param max plafond appliqué : celui de l'offre, ou celui de l'essai
     */
    record ProductUsage(long used, int max) {}
}
