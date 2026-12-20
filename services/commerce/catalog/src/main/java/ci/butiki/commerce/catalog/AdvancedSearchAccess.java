package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.PlanLimits;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * La recherche avancée est une fonction d'offre : le catalogue des offres (fonction {@code ADVANCED_SEARCH}) la donne
 * aux offres payées qui l'incluent. Repli : les offres listées dans {@link SearchProperties}, tant que le catalogue ne
 * décrit pas la fonction. Pendant l'essai, ou avec une autre offre, la recherche simple de la vitrine reste celle
 * d'aujourd'hui.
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
                .map(l -> l.has(PlanLimits.ADVANCED_SEARCH) || properties.includes(l.planCode()))
                .orElse(false);
    }
}
