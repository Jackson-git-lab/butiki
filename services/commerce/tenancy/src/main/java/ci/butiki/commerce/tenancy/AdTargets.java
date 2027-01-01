package ci.butiki.commerce.tenancy;

import java.util.UUID;

/**
 * Pages de la boutique courante vers lesquelles une publicité peut mener (implémenté par le module catalogue).
 */
public interface AdTargets {

    /** La catégorie existe dans la boutique. */
    boolean hasCategory(UUID categoryId);

    /** Le produit existe dans la boutique, en vente ou non. */
    boolean hasProduct(UUID productId);

    /** Le produit est visible sur la vitrine. */
    boolean isOnSale(UUID productId);
}
