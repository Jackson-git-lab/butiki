package ci.butiki.commerce.catalog;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param maxProducts produits non archivés par boutique : le plafond de l'offre Essentiel, en attendant que
 *     l'abonnement de la boutique le fixe
 */
@ConfigurationProperties("butiki.catalog")
public record CatalogProperties(@DefaultValue("200") int maxProducts) {}
