package ci.butiki.commerce.catalog;

import java.util.List;
import java.util.UUID;

/**
 * Produits en vente dont le stock est bas, dans la boutique courante : de quoi alerter le commerçant (accueil du
 * back-office) sans exposer les tables du catalogue aux autres modules.
 *
 * <p>Un produit est en stock bas quand son stock est au niveau d'alerte fixé par le commerçant, ou en dessous. Sans
 * niveau fixé (0), c'est le seuil par défaut du service ({@code butiki.catalog.low-stock-threshold}) qui sert.
 */
public interface LowStockAlerts {

    /**
     * @param limit nombre maximal de produits détaillés ; le total, lui, compte tous les produits en stock bas
     */
    LowStock lowStock(int limit);

    /** @param items les moins fournis d'abord */
    record LowStock(long total, List<Item> items) {}

    /**
     * @param stockQuantity stock restant, 0 si le produit est épuisé
     * @param threshold niveau d'alerte appliqué à ce produit
     */
    record Item(UUID productId, String name, int stockQuantity, int threshold) {}
}
