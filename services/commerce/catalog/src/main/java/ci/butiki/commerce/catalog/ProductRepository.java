package ci.butiki.commerce.catalog;

import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Ne voit que les produits de la boutique courante : filtre Hibernate et Row-Level Security. */
interface ProductRepository extends JpaRepository<Product, ShopScopedId>, JpaSpecificationExecutor<Product> {

    long countByStatusIn(Collection<ProductStatus> statuses);

    /** Produits portant ces références ({@code skus} en minuscules : la référence ne distingue pas la casse). */
    @Query("select p from Product p where lower(p.sku) in :skus")
    List<Product> findAllBySkuLowerIn(@Param("skus") Collection<String> skus);

    /** Produits en vente au niveau d'alerte ou en dessous ({@code fallback} quand le commerçant n'en a pas fixé). */
    @Query("""
            select count(p) from Product p
            where p.status = ci.butiki.commerce.catalog.ProductStatus.ACTIVE
              and p.stockQuantity <= case when p.lowStockThreshold > 0 then p.lowStockThreshold else :fallback end
            """)
    long countLowStock(@Param("fallback") int fallback);

    /** Les mêmes produits, les moins fournis d'abord, sans charger les produits (ni photos ni déclinaisons). */
    @Query("""
            select new ci.butiki.commerce.catalog.LowStockAlerts$Item(p.id, p.name, p.stockQuantity,
                case when p.lowStockThreshold > 0 then p.lowStockThreshold else :fallback end)
            from Product p
            where p.status = ci.butiki.commerce.catalog.ProductStatus.ACTIVE
              and p.stockQuantity <= case when p.lowStockThreshold > 0 then p.lowStockThreshold else :fallback end
            order by p.stockQuantity asc, p.name asc, p.id asc
            """)
    List<LowStockAlerts.Item> findLowStock(@Param("fallback") int fallback, Pageable pageable);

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
