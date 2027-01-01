package ci.butiki.commerce.orders;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface PickupPointRepository extends JpaRepository<PickupPoint, PickupPointKey> {

    /** Points de la boutique courante (filtre Hibernate), dans leur ordre d'affichage. */
    List<PickupPoint> findAllByOrderByPositionAscCreatedAtAsc();

    @Modifying
    @Query(value = "delete from orders.pickup_points where shop_id = :shopId", nativeQuery = true)
    int deleteShop(@Param("shopId") UUID shopId);

    /** La copie gardée sur les commandes est une adresse du vendeur : elle part avec la boutique. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            update orders.orders set pickup_name = null, pickup_address = null, version = version + 1
            where shop_id = :shopId and (pickup_name is not null or pickup_address is not null)
            """, nativeQuery = true)
    int eraseFromOrders(@Param("shopId") UUID shopId);
}
