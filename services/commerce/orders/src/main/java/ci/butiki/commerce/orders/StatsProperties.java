package ci.butiki.commerce.orders;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param cacheTtl durée de garde d'une réponse dans Valkey : assez courte pour que le commerçant voie ses ventes
 *     récentes, assez longue pour absorber les rechargements
 * @param topProducts produits les plus vendus renvoyés
 * @param lowStockItems produits en stock bas détaillés
 */
@ConfigurationProperties("butiki.stats")
public record StatsProperties(
        @DefaultValue("60s") Duration cacheTtl,
        @DefaultValue("10") int topProducts,
        @DefaultValue("5") int lowStockItems) {}
