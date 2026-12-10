package ci.butiki.commerce.catalog;

import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Ne voit que les produits de la boutique courante : filtre Hibernate et Row-Level Security. */
interface ProductRepository extends JpaRepository<Product, ShopScopedId>, JpaSpecificationExecutor<Product> {

    long countByStatusIn(Collection<ProductStatus> statuses);
}
