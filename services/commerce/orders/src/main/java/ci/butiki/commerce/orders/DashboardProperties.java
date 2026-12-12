package ci.butiki.commerce.orders;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param lowStockItems produits détaillés dans l'alerte « stock bas » de l'accueil (le total compte tous les
 *     produits concernés)
 */
@ConfigurationProperties("butiki.dashboard")
public record DashboardProperties(@DefaultValue("5") int lowStockItems) {}
