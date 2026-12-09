package ci.butiki.commerce.shop;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Ne voit que la boutique courante : filtre Hibernate et Row-Level Security. */
public interface ShopRepository extends JpaRepository<Shop, UUID> {}
