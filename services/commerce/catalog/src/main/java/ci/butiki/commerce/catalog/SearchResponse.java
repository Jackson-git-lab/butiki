package ci.butiki.commerce.catalog;

import ci.butiki.commerce.catalog.SearchHighlighter.TextPart;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Réponses de la recherche avancée de la vitrine. */
final class SearchResponse {

    private SearchResponse() {}

    /**
     * @param nextCursor à rendre tel quel pour la page suivante ; {@code null} : dernière page
     * @param totalItems nombre de produits qui correspondent, seulement sur la première page
     * @param sort tri appliqué : relevance, newest, price_asc ou price_desc
     */
    record SearchPage(
            List<SearchHit> items,
            @Schema(nullable = true) String nextCursor,
            @Schema(nullable = true) Long totalItems,
            String sort) {}

    /**
     * @param nameParts le nom en morceaux, ceux qui correspondent à la recherche marqués ; absent sans
     *     {@code highlight=true}
     * @param descriptionParts même chose pour le début de la description
     */
    record SearchHit(
            PublicProduct product,
            @Schema(nullable = true) List<TextPart> nameParts,
            @Schema(nullable = true) List<TextPart> descriptionParts) {}

    /** Une suggestion pendant la saisie : le produit, pour y aller directement. */
    record Suggestion(UUID productId, String name) {}

    record SuggestionList(List<Suggestion> suggestions) {}

    /**
     * Ce qu'on peut filtrer dans cette boutique.
     *
     * @param minPrice prix le plus bas parmi les produits en vente ; {@code null} sans produit
     * @param options options des variantes : « Taille » → [« M », « L »]
     */
    record SearchFacets(
            @Schema(nullable = true) Long minPrice,
            @Schema(nullable = true) Long maxPrice,
            Map<String, List<String>> options) {}
}
