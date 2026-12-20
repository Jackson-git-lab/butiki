package ci.butiki.commerce.catalog;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Recherche avancée de la vitrine.
 *
 * @param plans codes des offres qui incluent la recherche avancée ; les autres gardent la recherche simple
 * @param searchPerMinute requêtes de recherche (et de filtres) par adresse IP et par boutique, par minute
 * @param suggestPerMinute requêtes de suggestion par adresse IP et par boutique, par minute
 * @param suggestionTtl durée de vie d'une liste de suggestions dans Valkey
 */
@ConfigurationProperties("butiki.search")
public record SearchProperties(
        @DefaultValue({"PRO", "BUSINESS"}) List<String> plans,
        @DefaultValue("60") int searchPerMinute,
        @DefaultValue("120") int suggestPerMinute,
        @DefaultValue("60s") Duration suggestionTtl) {

    boolean includes(String planCode) {
        return planCode != null && plans.stream().anyMatch(p -> p.equalsIgnoreCase(planCode));
    }
}
