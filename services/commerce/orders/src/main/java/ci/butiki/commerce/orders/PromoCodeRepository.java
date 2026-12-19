package ci.butiki.commerce.orders;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Codes promo de la boutique courante (filtre Hibernate et Row-Level Security) et leurs utilisations.
 *
 * <p>Les requêtes natives portent le compteur {@code used_count} et la table des utilisations : elles sont atomiques
 * côté base, sans relire ni réécrire l'entité. À appeler dans la transaction de la commande ou de l'annulation.
 */
interface PromoCodeRepository extends JpaRepository<PromoCode, PromoCodeKey> {

    Optional<PromoCode> findByCode(String code);

    List<PromoCode> findAllByOrderByCreatedAtDescIdDesc();

    /**
     * Prend une utilisation si le code est actif, commencé, non terminé et pas épuisé. Une seule ligne touchée : la
     * ligne reste verrouillée jusqu'à la fin de la transaction, ce qui sérialise les commandes qui visent le même code.
     *
     * @return 1 si l'utilisation est prise, 0 sinon
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE orders.promo_codes SET used_count = used_count + 1
            WHERE shop_id = :shopId AND id = :id AND active
              AND now() >= starts_at AND now() < coalesce(ends_at, 'infinity')
              AND (max_uses IS NULL OR used_count < max_uses)
            """, nativeQuery = true)
    int takeUse(@Param("shopId") UUID shopId, @Param("id") UUID id);

    /** Reprend une utilisation sans vérifier les plafonds : le client a déjà payé (paiement arrivé en retard). */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE orders.promo_codes SET used_count = used_count + 1
            WHERE shop_id = :shopId AND id = :id
            """, nativeQuery = true)
    int retakeUse(@Param("shopId") UUID shopId, @Param("id") UUID id);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE orders.promo_codes SET used_count = greatest(used_count - 1, 0)
            WHERE shop_id = :shopId AND id = :id
            """, nativeQuery = true)
    int giveBackUse(@Param("shopId") UUID shopId, @Param("id") UUID id);

    /** Utilisations de ce client qui comptent encore (celles rendues par une annulation ne comptent plus). */
    @Query(value = """
            SELECT count(*) FROM orders.promo_code_redemptions
            WHERE shop_id = :shopId AND promo_code_id = :id AND customer_phone = :phone AND released_at IS NULL
            """, nativeQuery = true)
    long countActiveUses(@Param("shopId") UUID shopId, @Param("id") UUID id, @Param("phone") String phone);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO orders.promo_code_redemptions
                (shop_id, order_id, promo_code_id, customer_phone, discount_amount)
            VALUES (:shopId, :orderId, :id, :phone, :discount)
            """, nativeQuery = true)
    int recordRedemption(
            @Param("shopId") UUID shopId,
            @Param("orderId") UUID orderId,
            @Param("id") UUID id,
            @Param("phone") String phone,
            @Param("discount") long discount);

    /** Marque l'utilisation de la commande comme rendue ; renvoie le code, ou rien si elle l'était déjà (ou n'existe pas). */
    @Query(value = """
            UPDATE orders.promo_code_redemptions SET released_at = now()
            WHERE shop_id = :shopId AND order_id = :orderId AND released_at IS NULL
            RETURNING promo_code_id
            """, nativeQuery = true)
    List<UUID> releaseRedemption(@Param("shopId") UUID shopId, @Param("orderId") UUID orderId);

    /** Fait de nouveau compter l'utilisation d'une commande annulée dont le paiement est arrivé en retard. */
    @Query(value = """
            UPDATE orders.promo_code_redemptions SET released_at = NULL
            WHERE shop_id = :shopId AND order_id = :orderId AND released_at IS NOT NULL
            RETURNING promo_code_id
            """, nativeQuery = true)
    List<UUID> resumeRedemption(@Param("shopId") UUID shopId, @Param("orderId") UUID orderId);

    /** Le code a déjà servi à une commande, même annulée depuis : on ne le supprime plus. */
    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM orders.promo_code_redemptions
                           WHERE shop_id = :shopId AND promo_code_id = :id)
            """, nativeQuery = true)
    boolean hasBeenUsed(@Param("shopId") UUID shopId, @Param("id") UUID id);
}
