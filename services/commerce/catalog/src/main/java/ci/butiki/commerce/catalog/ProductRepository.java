package ci.butiki.commerce.catalog;

import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Ne voit que les produits de la boutique courante : filtre Hibernate et Row-Level Security. */
interface ProductRepository extends JpaRepository<Product, ShopScopedId>, JpaSpecificationExecutor<Product> {

    long countByStatusIn(Collection<ProductStatus> statuses);

    /**
     * Recherche de la vitrine, produits en vente seulement : plein texte ({@code prefixes} : « robe:* & wax:* »),
     * ou nom proche (trigrammes) pour rattraper une faute de frappe. Requête SQL native : le filtre Hibernate ne
     * s'y applique pas, la Row-Level Security si.
     */
    @Query(value = """
                    SELECT p.* FROM catalog.products p
                    WHERE p.status = 'ACTIVE'
                      AND (CAST(:categoryId AS text) IS NULL OR p.category_id = CAST(CAST(:categoryId AS text) AS uuid))
                      AND (p.search_vector @@ to_tsquery('simple', catalog.search_text(:prefixes))
                           OR public.similarity(catalog.search_text(p.name), catalog.search_text(:query)) > 0.3)
                    ORDER BY ts_rank(p.search_vector, to_tsquery('simple', catalog.search_text(:prefixes))) DESC,
                             public.similarity(catalog.search_text(p.name), catalog.search_text(:query)) DESC,
                             p.created_at DESC, p.id DESC
                    """, countQuery = """
                    SELECT count(*) FROM catalog.products p
                    WHERE p.status = 'ACTIVE'
                      AND (CAST(:categoryId AS text) IS NULL OR p.category_id = CAST(CAST(:categoryId AS text) AS uuid))
                      AND (p.search_vector @@ to_tsquery('simple', catalog.search_text(:prefixes))
                           OR public.similarity(catalog.search_text(p.name), catalog.search_text(:query)) > 0.3)
                    """, nativeQuery = true)
    Page<Product> searchOnSale(
            @Param("query") String query,
            @Param("prefixes") String prefixes,
            @Param("categoryId") String categoryId,
            Pageable pageable);
}
