package ci.butiki.commerce.catalog;

import java.util.Collection;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Ne voit que les produits de la boutique courante : filtre Hibernate et Row-Level Security. */
interface ProductRepository extends JpaRepository<Product, ShopScopedId> {

    long countByStatusIn(Collection<ProductStatus> statuses);

    @Query("""
            select p from Product p
            where p.status in :statuses
              and (:categoryId is null or p.categoryId = :categoryId)
              and (:search is null or lower(p.name) like :search)
            """)
    Page<Product> search(
            @Param("statuses") Collection<ProductStatus> statuses,
            @Param("categoryId") UUID categoryId,
            @Param("search") String search,
            Pageable pageable);
}
