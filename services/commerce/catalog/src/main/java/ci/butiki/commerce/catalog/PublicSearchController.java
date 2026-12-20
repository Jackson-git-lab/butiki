package ci.butiki.commerce.catalog;

import ci.butiki.commerce.catalog.SearchRateLimiter.Kind;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Recherche avancée de la vitrine, sans connexion, réservée aux offres qui l'incluent (les autres gardent la liste
 * {@code /products?q=}). Limitée par adresse IP et par boutique.
 */
@RestController
@Tag(name = "Vitrine")
class PublicSearchController {

    static final String CLIENT_IP = "X-Client-Ip";
    private static final Duration CACHE = Duration.ofSeconds(30);

    private final ShopDirectory directory;
    private final ProductSearch search;
    private final AdvancedSearchAccess access;
    private final SearchRateLimiter limiter;
    private final SuggestionCache suggestionCache;

    PublicSearchController(
            ShopDirectory directory,
            ProductSearch search,
            AdvancedSearchAccess access,
            SearchRateLimiter limiter,
            SuggestionCache suggestionCache) {
        this.directory = directory;
        this.search = search;
        this.access = access;
        this.limiter = limiter;
        this.suggestionCache = suggestionCache;
    }

    @GetMapping("/public/shops/{slug}/products/search")
    @Operation(
            summary = "Recherche avancée",
            description = "Sans connexion, offres avec recherche avancée. Plein texte sans accents ni casse (début de"
                    + " mot, fautes de frappe légères), filtres, tris et pagination par curseur : rendre"
                    + " `nextCursor` tel quel dans `cursor` pour la page suivante, avec les mêmes autres paramètres."
                    + " Sans `q`, les produits les plus récents d'abord.")
    @ApiResponse(responseCode = "200", description = "Une page de produits")
    @ApiResponse(responseCode = "400", description = "search.invalid : paramètre refusé (champs dans `fields`)")
    @ApiResponse(
            responseCode = "403",
            description = "search.not-included : l'offre de la boutique n'inclut pas la recherche avancée")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue ou pas encore en ligne")
    @ApiResponse(
            responseCode = "429",
            description = "search.too-many : trop de requêtes depuis cette adresse, réessayer après Retry-After")
    ResponseEntity<SearchResponse.SearchPage> search(
            @PathVariable String slug,
            @Parameter(description = "Mots cherchés, 100 caractères au plus") @RequestParam(required = false) String q,
            @Parameter(description = "Identifiant de catégorie") @RequestParam(required = false) String category,
            @Parameter(description = "Prix minimum, en unités entières de la devise de la boutique")
                    @RequestParam(required = false)
                    Long minPrice,
            @Parameter(description = "Prix maximum, en unités entières de la devise de la boutique")
                    @RequestParam(required = false)
                    Long maxPrice,
            @Parameter(description = "Seulement les produits disponibles (la variante choisie, avec `option`)")
                    @RequestParam(required = false)
                    Boolean inStock,
            @Parameter(description = "relevance (défaut avec q), newest (défaut sans q), price_asc ou price_desc")
                    @RequestParam(required = false)
                    String sort,
            @Parameter(
                            description = "Option de variante « Nom:valeur », répétable (5 noms au plus) ; un même nom"
                                    + " répété accepte l'une de ses valeurs")
                    @RequestParam(required = false)
                    List<String> option,
            @Parameter(description = "`nextCursor` de la page précédente") @RequestParam(required = false)
                    String cursor,
            @Parameter(description = "Produits par page, 24 par défaut, 48 au plus") @RequestParam(required = false)
                    Integer limit,
            @Parameter(
                            description = "Rendre le nom et le début de la description en morceaux, ceux qui"
                                    + " correspondent marqués")
                    @RequestParam(required = false)
                    Boolean highlight,
            HttpServletRequest http) {
        return guarded(slug, Kind.SEARCH, http, shopId -> {
            var request =
                    SearchRequest.of(q, category, minPrice, maxPrice, inStock, sort, option, cursor, limit, highlight);
            return search.search(request);
        });
    }

    @GetMapping("/public/shops/{slug}/products/suggest")
    @Operation(
            summary = "Suggestions pendant la saisie",
            description = "Sans connexion, offres avec recherche avancée. Au plus 8 noms de produits en vente qui"
                    + " commencent par ce qui est tapé (2 lettres au moins), gardés 60 s dans Valkey.")
    @ApiResponse(responseCode = "200", description = "Les suggestions, éventuellement aucune")
    @ApiResponse(responseCode = "400", description = "search.invalid : requête trop longue")
    @ApiResponse(
            responseCode = "403",
            description = "search.not-included : l'offre de la boutique n'inclut pas la recherche avancée")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue ou pas encore en ligne")
    @ApiResponse(
            responseCode = "429",
            description = "search.too-many : trop de requêtes depuis cette adresse, réessayer après Retry-After")
    ResponseEntity<SearchResponse.SuggestionList> suggest(
            @PathVariable String slug,
            @Parameter(description = "Début de ce que le client tape, 100 caractères au plus")
                    @RequestParam(required = false)
                    String q,
            HttpServletRequest http) {
        return guarded(slug, Kind.SUGGEST, http, shopId -> {
            if (q != null && q.length() > SearchRequest.MAX_QUERY_LENGTH) {
                throw new SearchRequest.Invalid(List.of("q"));
            }
            List<String> words = SearchRequest.words(q);
            String prefix = SearchRequest.fold(String.join(" ", words));
            var cached = suggestionCache.get(shopId, prefix);
            if (cached.isPresent()) {
                return new SearchResponse.SuggestionList(cached.get());
            }
            var suggestions = search.suggest(words);
            suggestionCache.put(shopId, prefix, suggestions);
            return new SearchResponse.SuggestionList(suggestions);
        });
    }

    @GetMapping("/public/shops/{slug}/products/facets")
    @Operation(
            summary = "Filtres proposés",
            description = "Sans connexion, offres avec recherche avancée. Fourchette de prix et options des variantes"
                    + " (Taille, Couleur…) des produits en vente, pour construire les filtres.")
    @ApiResponse(responseCode = "200", description = "Les filtres de la boutique")
    @ApiResponse(
            responseCode = "403",
            description = "search.not-included : l'offre de la boutique n'inclut pas la recherche avancée")
    @ApiResponse(responseCode = "404", description = "Boutique inconnue ou pas encore en ligne")
    @ApiResponse(
            responseCode = "429",
            description = "search.too-many : trop de requêtes depuis cette adresse, réessayer après Retry-After")
    ResponseEntity<SearchResponse.SearchFacets> facets(@PathVariable String slug, HttpServletRequest http) {
        return guarded(slug, Kind.SEARCH, http, shopId -> search.facets());
    }

    /** Boutique en ligne, offre avec recherche avancée, débit respecté : dans cet ordre, puis le travail. */
    private <T> ResponseEntity<T> guarded(
            String slug, Kind kind, HttpServletRequest http, java.util.function.Function<UUID, T> work) {
        UUID shopId = directory.publishedShopId(slug).orElse(null);
        if (shopId == null) {
            return ResponseEntity.notFound().build();
        }
        if (!access.includedFor(shopId)) {
            throw refused(
                    HttpStatus.FORBIDDEN, "search.not-included", "Recherche avancée non incluse dans l'offre", null);
        }
        limiter.hit(kind, shopId, clientIp(http)).ifPresent(wait -> {
            throw refused(HttpStatus.TOO_MANY_REQUESTS, "search.too-many", "Trop de recherches", wait);
        });
        Supplier<T> run = () -> work.apply(shopId);
        T body = ShopContext.run(shopId, run);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(CACHE).cachePublic())
                .body(body);
    }

    private static ErrorResponseException refused(HttpStatus status, String code, String title, Duration retryAfter) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("code", code);
        var exception = new ErrorResponseException(status, problem, null);
        exception.getHeaders().setCacheControl(CacheControl.noStore());
        if (retryAfter != null) {
            exception.getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter.toSeconds()));
        }
        return exception;
    }

    /** Le service n'est joignable que par la passerelle, qui écrase {@code X-Client-Ip} ; sinon, la connexion. */
    static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader(CLIENT_IP);
        return forwarded == null || forwarded.isBlank() ? request.getRemoteAddr() : forwarded.strip();
    }
}
