package ci.butiki.commerce.orders;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Numéros bloqués de la boutique courante (filtre Hibernate et Row-Level Security). */
interface BlockedPhoneRepository extends JpaRepository<BlockedPhone, BlockedPhoneKey> {

    Page<BlockedPhone> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    Optional<BlockedPhone> findByPhone(String phone);

    boolean existsByPhone(String phone);

    /** @return 0 si le numéro était déjà bloqué, y compris par une demande simultanée */
    @Modifying
    @Query(value = """
            insert into orders.blocked_phones (shop_id, id, phone)
            values (:shopId, :id, :phone)
            on conflict (shop_id, phone) do nothing
            """, nativeQuery = true)
    int insert(@Param("shopId") UUID shopId, @Param("id") UUID id, @Param("phone") String phone);

    @Modifying
    @Query(value = "delete from orders.blocked_phones where shop_id = :shopId and id = :id", nativeQuery = true)
    void deleteBlock(@Param("shopId") UUID shopId, @Param("id") UUID id);

    @Modifying
    @Query(value = "delete from orders.blocked_phones where shop_id = :shopId and phone = :phone", nativeQuery = true)
    void deletePhone(@Param("shopId") UUID shopId, @Param("phone") String phone);

    @Modifying
    @Query(value = "delete from orders.blocked_phones where shop_id = :shopId", nativeQuery = true)
    void deleteShop(@Param("shopId") UUID shopId);
}
