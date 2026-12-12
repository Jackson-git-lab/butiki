package ci.butiki.commerce.catalog;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param maxProducts produits non archivés par boutique : le plafond de l'offre Essentiel, en attendant que
 *     l'abonnement de la boutique le fixe
 * @param lowStockThreshold stock à partir duquel un produit est signalé « en stock bas » quand le commerçant n'a
 *     pas fixé de niveau d'alerte pour lui
 */
@ConfigurationProperties("butiki.catalog")
public record CatalogProperties(
        @DefaultValue("200") int maxProducts,
        @DefaultValue("5") int lowStockThreshold) {}
