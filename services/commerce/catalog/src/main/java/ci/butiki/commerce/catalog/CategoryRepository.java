package ci.butiki.commerce.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface CategoryRepository extends JpaRepository<Category, ShopScopedId> {

    List<Category> findAllByOrderByPositionAscNameAsc();

    boolean existsByNameIgnoreCase(String name);
}
