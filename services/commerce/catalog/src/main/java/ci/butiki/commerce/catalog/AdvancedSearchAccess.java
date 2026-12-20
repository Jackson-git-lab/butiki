package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.PlanLimits;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * La recherche avancée est une fonction d'offre : seules les offres payées listées dans {@link SearchProperties}
 * l'incluent. Pendant l'essai, ou avec une autre offre, la recherche simple de la vitrine reste celle d'aujourd'hui.
 */
@Component
class AdvancedSearchAccess {

    private final PlanLimits limits;
    private final SearchProperties properties;

    AdvancedSearchAccess(PlanLimits limits, SearchProperties properties) {
        this.limits = limits;
        this.properties = properties;
    }

    boolean includedFor(UUID shopId) {
        return limits.forShop(shopId)
                .map(l -> properties.includes(l.planCode()))
                .orElse(false);
    }
}
