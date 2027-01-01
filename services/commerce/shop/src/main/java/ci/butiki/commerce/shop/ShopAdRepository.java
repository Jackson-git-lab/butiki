package ci.butiki.commerce.shop;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Ne voit que les publicités de la boutique courante : filtre Hibernate et Row-Level Security. */
interface ShopAdRepository extends JpaRepository<ShopAd, ShopAd.Key> {

    List<ShopAd> findAllByOrderByKindAscPositionAsc();

    /** Verrouille la boutique jusqu'à la fin de la transaction : les plafonds et l'ordre tiennent à plusieurs. */
    @Query(value = "select id from shop.shops where id = :shopId for update", nativeQuery = true)
    List<UUID> lockShop(@Param("shopId") UUID shopId);
}
