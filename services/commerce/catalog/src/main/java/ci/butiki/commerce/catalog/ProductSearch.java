package ci.butiki.commerce.catalog;

import ci.butiki.commerce.catalog.SearchResponse.SearchFacets;
import ci.butiki.commerce.catalog.SearchResponse.SearchHit;
import ci.butiki.commerce.catalog.SearchResponse.Suggestion;
import ci.butiki.commerce.tenancy.ShopContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recherche avancée dans PostgreSQL, parmi les produits en vente de la boutique courante.
 *
 * <p>Texte : plein texte {@code simple} sans accents (chaque mot vaut aussi comme début de mot), ou nom proche par
 * trigrammes (faute de frappe, mot partiel). Pertinence : rang plein texte, plus proximité du nom, plus un bonus quand
 * le nom commence par la requête. Chaque tri a une clé entière et départage par l'identifiant : le curseur
 * ({@code (clé, id)} du dernier produit) reste stable même si des produits changent entre deux pages.
 *
 * <p>Tout le SQL est construit à partir de morceaux fixes ; les valeurs de l'utilisateur ne passent que par des
 * paramètres nommés.
 */
@Service
class ProductSearch {

    /** Seuil de proximité d'un mot de la requête avec le nom d'un produit (fautes de frappe, mots partiels). */
    static final String SIMILARITY = "0.5";

    static final int MAX_SUGGESTIONS = 8;
    static final int MIN_SUGGESTION_LENGTH = 2;
    private static final int MAX_FACET_VALUES = 30;
    private static final int MAX_FACET_NAMES = 10;
    private static final int DESCRIPTION_EXCERPT = 160;

    private final EntityManager em;
    private final ProductRepository products;

    ProductSearch(EntityManager em, ProductRepository products) {
        this.em = em;
        this.products = products;
    }

    /** Un produit rendu par {@code search}, avec la clé du tri qui l'a placé là. */
    private record Row(UUID id, long key) {}

    /** Page de produits en vente ; {@code nextCursor} vide à la dernière page. */
    @Transactional(readOnly = true)
    SearchResponse.SearchPage search(SearchRequest request) {
        UUID shopId = ShopContext.require();
        SearchCursor cursor = null;
        if (request.cursor() != null) {
            cursor = SearchCursor.decode(request.cursor())
                    .filter(c -> c.sort() == request.sort() && c.fingerprint().equals(request.fingerprint()))
                    .orElseThrow(() -> new SearchRequest.Invalid(List.of("cursor")));
        }
        var params = new LinkedHashMap<String, Object>();
        String from = from(request, shopId, params);

        var sql = new StringBuilder("SELECT id, k FROM (SELECT p.id AS id, ")
                .append(key(request))
                .append(" AS k ")
                .append(from)
                .append(") r");
        var withCursor = new LinkedHashMap<>(params);
        if (cursor != null) {
            sql.append(" WHERE (k, id) ")
                    .append(request.sort().descending() ? "<" : ">")
                    .append(" (CAST(:cursorKey AS bigint), CAST(:cursorId AS uuid))");
            withCursor.put("cursorKey", cursor.key());
            withCursor.put("cursorId", cursor.id().toString());
        }
        String direction = request.sort().descending() ? "DESC" : "ASC";
        sql.append(" ORDER BY k ")
                .append(direction)
                .append(", id ")
                .append(direction)
                .append(" LIMIT :limit");
        withCursor.put("limit", request.limit() + 1);

        List<Row> rows = new ArrayList<>();
        for (Object r : query(sql.toString(), withCursor).getResultList()) {
            Object[] columns = (Object[]) r;
            rows.add(new Row(UUID.fromString(columns[0].toString()), ((Number) columns[1]).longValue()));
        }
        boolean more = rows.size() > request.limit();
        List<Row> page = more ? rows.subList(0, request.limit()) : rows;

        Long total = cursor == null ? count(from, params) : null;
        String next = more
                ? new SearchCursor(
                                request.sort(),
                                page.getLast().key(),
                                page.getLast().id(),
                                request.fingerprint())
                        .encode()
                : null;
        return new SearchResponse.SearchPage(
                items(shopId, page, request), next, total, request.sort().code());
    }

    private List<SearchHit> items(UUID shopId, List<Row> page, SearchRequest request) {
        var byId = new LinkedHashMap<UUID, Product>();
        products.findAllById(
                        page.stream().map(r -> new ShopScopedId(shopId, r.id())).toList())
                .forEach(p -> byId.put(p.getId(), p));
        var items = new ArrayList<SearchHit>();
        for (Row row : page) {
            Product product = byId.get(row.id());
            if (product == null) {
                continue; // retiré de la base entre la recherche et la lecture
            }
            items.add(
                    request.highlight()
                            ? highlighted(product, request.words())
                            : new SearchHit(PublicProduct.of(product), null, null));
        }
        return items;
    }

    private static SearchHit highlighted(Product product, List<String> words) {
        String description = product.getDescription();
        if (description != null && description.length() > DESCRIPTION_EXCERPT) {
            description = description.substring(0, DESCRIPTION_EXCERPT);
        }
        return new SearchHit(
                PublicProduct.of(product),
                SearchHighlighter.highlight(product.getName(), words),
                SearchHighlighter.highlight(description, words));
    }

    private long count(String from, Map<String, Object> params) {
        return ((Number) query("SELECT count(*) " + from, params).getSingleResult()).longValue();
    }

    /** FROM et WHERE communs à la page et au décompte ; les valeurs sont ajoutées à {@code params}. */
    private static String from(SearchRequest request, UUID shopId, Map<String, Object> params) {
        var from = new StringBuilder("FROM catalog.products p ");
        var where = new StringBuilder("WHERE p.shop_id = CAST(:shopId AS uuid) AND p.status = 'ACTIVE'");
        params.put("shopId", shopId.toString());
        boolean text = !request.words().isEmpty();
        if (text) {
            from.append("CROSS JOIN LATERAL (SELECT to_tsquery('simple', catalog.search_text(:prefixes)) AS tsq, ")
                    .append("catalog.search_text(:text) AS txt) s ");
            params.put("prefixes", request.prefixes(""));
            params.put("text", request.text());
            where.append(" AND (p.search_vector @@ s.tsq")
                    .append(" OR public.word_similarity(s.txt, catalog.search_text(p.name)) > ")
                    .append(SIMILARITY)
                    .append(')');
        }
        if (request.categoryId() != null) {
            where.append(" AND p.category_id = CAST(:categoryId AS uuid)");
            params.put("categoryId", request.categoryId().toString());
        }
        if (request.minPrice() != null) {
            where.append(" AND p.price_amount >= :minPrice");
            params.put("minPrice", request.minPrice());
        }
        if (request.maxPrice() != null) {
            where.append(" AND p.price_amount <= :maxPrice");
            params.put("maxPrice", request.maxPrice());
        }
        boolean byOption = !request.options().isEmpty();
        if (request.inStock() && !byOption) {
            where.append(" AND p.stock_quantity > 0");
        }
        if (byOption) {
            // La même variante doit avoir toutes les options demandées ; avec « en stock », c'est elle qui doit l'être.
            where.append(" AND EXISTS (SELECT 1 FROM catalog.product_variants v")
                    .append(" WHERE v.shop_id = p.shop_id AND v.product_id = p.id");
            if (request.inStock()) {
                where.append(" AND v.stock_quantity > 0");
            }
            int n = 0;
            for (var option : request.options().entrySet()) {
                where.append(" AND EXISTS (SELECT 1 FROM jsonb_each_text(v.options) o")
                        .append(" WHERE catalog.search_text(o.key) = catalog.search_text(:optionName")
                        .append(n)
                        .append(") AND catalog.search_text(o.value) IN (");
                params.put("optionName" + n, option.getKey());
                for (int i = 0; i < option.getValue().size(); i++) {
                    where.append(i == 0 ? "" : ", ")
                            .append("catalog.search_text(:optionValue")
                            .append(n)
                            .append('_')
                            .append(i)
                            .append(')');
                    params.put("optionValue" + n + "_" + i, option.getValue().get(i));
                }
                where.append("))");
                n++;
            }
            where.append(')');
        }
        return from.append(where).toString();
    }

    /** Clé du tri, entière : le curseur la garde telle quelle. */
    private static String key(SearchRequest request) {
        return switch (request.sort()) {
            case RELEVANCE ->
                "CAST(round(CAST((ts_rank(p.search_vector, s.tsq)"
                        + " + public.word_similarity(s.txt, catalog.search_text(p.name))"
                        + " + CASE WHEN starts_with(catalog.search_text(p.name), s.txt) THEN 0.5 ELSE 0 END)"
                        + " * 1000000 AS numeric)) AS bigint)";
            case NEWEST -> "CAST(extract(epoch FROM p.created_at) * 1000000 AS bigint)";
            case PRICE_ASC, PRICE_DESC -> "p.price_amount";
        };
    }

    /**
     * Noms de produits qui commencent par ce que le client a tapé (début de mot dans le nom), sinon proches par
     * trigrammes. Vide sous {@value #MIN_SUGGESTION_LENGTH} lettres.
     */
    @Transactional(readOnly = true)
    List<Suggestion> suggest(List<String> words) {
        if (String.join("", words).length() < MIN_SUGGESTION_LENGTH) {
            return List.of();
        }
        UUID shopId = ShopContext.require();
        var request = new SearchRequest(
                words, null, null, null, false, SearchSort.RELEVANCE, Map.of(), null, MAX_SUGGESTIONS, false);
        var params = new LinkedHashMap<String, Object>();
        params.put("shopId", shopId.toString());
        params.put("prefixes", request.prefixes("A"));
        params.put("text", request.text());
        params.put("limit", MAX_SUGGESTIONS * 2);
        String base = "SELECT p.id, p.name FROM catalog.products p"
                + " CROSS JOIN LATERAL (SELECT to_tsquery('simple', catalog.search_text(:prefixes)) AS tsq,"
                + " catalog.search_text(:text) AS txt) s"
                + " WHERE p.shop_id = CAST(:shopId AS uuid) AND p.status = 'ACTIVE' AND ";
        // « A » : seulement le nom du produit (poids A), pas sa description.
        List<Suggestion> found = suggestions(
                base
                        + "p.search_vector @@ s.tsq ORDER BY starts_with(catalog.search_text(p.name), s.txt) DESC,"
                        + " ts_rank(p.search_vector, s.tsq) DESC, char_length(p.name), p.name, p.id LIMIT :limit",
                params);
        if (found.isEmpty()) {
            found = suggestions(
                    base
                            + "public.word_similarity(s.txt, catalog.search_text(p.name)) > " + SIMILARITY
                            + " ORDER BY public.word_similarity(s.txt, catalog.search_text(p.name)) DESC, p.name, p.id"
                            + " LIMIT :limit",
                    params);
        }
        return found;
    }

    private List<Suggestion> suggestions(String sql, Map<String, Object> params) {
        var distinct = new LinkedHashSet<String>();
        var result = new ArrayList<Suggestion>();
        for (Object r : query(sql, params).getResultList()) {
            Object[] columns = (Object[]) r;
            String name = columns[1].toString();
            if (distinct.add(SearchRequest.fold(name)) && result.size() < MAX_SUGGESTIONS) {
                result.add(new Suggestion(UUID.fromString(columns[0].toString()), name));
            }
        }
        return result;
    }

    /** Fourchette de prix et options proposées par les variantes des produits en vente. */
    @Transactional(readOnly = true)
    SearchFacets facets() {
        UUID shopId = ShopContext.require();
        Object[] prices = (Object[]) em.createNativeQuery("SELECT min(price_amount), max(price_amount)"
                        + " FROM catalog.products WHERE shop_id = CAST(:shopId AS uuid) AND status = 'ACTIVE'")
                .setParameter("shopId", shopId.toString())
                .getSingleResult();
        var options = new LinkedHashMap<String, List<String>>();
        List<?> rows = em.createNativeQuery("SELECT o.key, o.value FROM catalog.products p"
                        + " JOIN catalog.product_variants v ON v.shop_id = p.shop_id AND v.product_id = p.id"
                        + " CROSS JOIN LATERAL jsonb_each_text(v.options) o"
                        + " WHERE p.shop_id = CAST(:shopId AS uuid) AND p.status = 'ACTIVE'"
                        + " GROUP BY o.key, o.value ORDER BY o.key, o.value")
                .setParameter("shopId", shopId.toString())
                .getResultList();
        for (Object r : rows) {
            Object[] columns = (Object[]) r;
            String name = columns[0].toString();
            if (!options.containsKey(name) && options.size() >= MAX_FACET_NAMES) {
                continue;
            }
            var values = options.computeIfAbsent(name, k -> new ArrayList<>());
            if (values.size() < MAX_FACET_VALUES) {
                values.add(columns[1].toString());
            }
        }
        return new SearchFacets(number(prices[0]), number(prices[1]), options);
    }

    private static Long number(Object value) {
        return value == null ? null : value instanceof BigInteger b ? b.longValue() : ((Number) value).longValue();
    }

    private Query query(String sql, Map<String, Object> params) {
        Query query = em.createNativeQuery(sql);
        params.forEach(query::setParameter);
        return query;
    }
}
