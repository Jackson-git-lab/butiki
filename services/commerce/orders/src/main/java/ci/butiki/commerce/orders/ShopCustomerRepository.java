package ci.butiki.commerce.orders;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Clients de la boutique courante (filtre Hibernate et Row-Level Security).
 *
 * <p>Les requêtes natives servent au rapprochement, aux compteurs et à l'effacement : elles sont atomiques côté base
 * et passent par {@code shop_id}, que la Row-Level Security impose de toute façon. À appeler dans la transaction de la
 * commande ou de la demande du commerçant.
 */
interface ShopCustomerRepository extends JpaRepository<ShopCustomer, ShopCustomerKey> {

    /**
     * Clients actifs dont le nom, le téléphone ou l'e-mail contient la recherche, les derniers acheteurs d'abord.
     * Les motifs échappent « ! » (voir {@link CustomerSearch}).
     */
    @Query(value = """
            select c from ShopCustomer c
            where c.erasedAt is null
              and (lower(coalesce(c.name, '')) like :pattern escape '!'
                   or coalesce(c.email, '') like :pattern escape '!'
                   or coalesce(c.phone, '') like :phonePattern escape '!')
            order by c.lastOrderAt desc nulls last, c.id desc
            """, countQuery = """
            select count(c) from ShopCustomer c
            where c.erasedAt is null
              and (lower(coalesce(c.name, '')) like :pattern escape '!'
                   or coalesce(c.email, '') like :pattern escape '!'
                   or coalesce(c.phone, '') like :phonePattern escape '!')
            """)
    Page<ShopCustomer> search(
            @Param("pattern") String pattern, @Param("phonePattern") String phonePattern, Pageable pageable);

    /** Clients de la boutique courante qui ont accepté les offres par SMS ; un client effacé n'a plus d'accord. */
    long countBySmsMarketingConsentTrue();

    @Query(value = """
            select shop_customer_id from orders.customer_account_links
            where shop_id = :shopId and account_id = :accountId
            """, nativeQuery = true)
    Optional<UUID> findIdByAccount(@Param("shopId") UUID shopId, @Param("accountId") UUID accountId);

    @Query(
            value = "select id from orders.shop_customers where shop_id = :shopId and phone = :phone",
            nativeQuery = true)
    Optional<UUID> findIdByPhone(@Param("shopId") UUID shopId, @Param("phone") String phone);

    @Query(
            value = "select id from orders.shop_customers where shop_id = :shopId and email = :email",
            nativeQuery = true)
    Optional<UUID> findIdByEmail(@Param("shopId") UUID shopId, @Param("email") String email);

    /**
     * Crée le client, ou renvoie celui qui a déjà ce téléphone : deux commandes simultanées d'un nouveau numéro ne
     * créent qu'une fiche.
     */
    @Query(value = """
            insert into orders.shop_customers (shop_id, id, phone, name, currency)
            values (:shopId, :id, :phone, :name, :currency)
            on conflict (shop_id, phone) where phone is not null do update set updated_at = now()
            returning id
            """, nativeQuery = true)
    List<UUID> insertByPhone(
            @Param("shopId") UUID shopId,
            @Param("id") UUID id,
            @Param("phone") String phone,
            @Param("name") String name,
            @Param("currency") String currency);

    /**
     * Complète la fiche sans jamais écraser : le nom, le téléphone et l'e-mail manquants sont pris, et un contact déjà
     * porté par un autre client de la boutique est ignoré (pas de doublon).
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            update orders.shop_customers c set
                name = coalesce(c.name, cast(:name as text)),
                phone = coalesce(c.phone, case when cast(:phone as text) is not null and not exists (
                    select 1 from orders.shop_customers o
                    where o.shop_id = :shopId and o.phone = cast(:phone as text)) then cast(:phone as text) end),
                email = coalesce(c.email, case when cast(:email as text) is not null and not exists (
                    select 1 from orders.shop_customers o
                    where o.shop_id = :shopId and o.email = cast(:email as text)) then cast(:email as text) end)
            where c.shop_id = :shopId and c.id = :id and c.erased_at is null
            """, nativeQuery = true)
    int fillContact(
            @Param("shopId") UUID shopId,
            @Param("id") UUID id,
            @Param("name") String name,
            @Param("phone") String phone,
            @Param("email") String email);

    /**
     * Enregistre le consentement donné à la commande, avec la version du libellé vue par le client ; la date et la
     * version ne changent que si le consentement n'était pas donné.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            update orders.shop_customers
            set sms_marketing_consent = true, sms_consent_changed_at = :now, sms_consent_version = :version
            where shop_id = :shopId and id = :id and not sms_marketing_consent and erased_at is null
            """, nativeQuery = true)
    int grantSmsConsent(
            @Param("shopId") UUID shopId,
            @Param("id") UUID id,
            @Param("now") Instant now,
            @Param("version") String version);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into orders.customer_account_links (shop_id, account_id, shop_customer_id)
            values (:shopId, :accountId, :id)
            on conflict do nothing
            """, nativeQuery = true)
    int linkAccount(@Param("shopId") UUID shopId, @Param("accountId") UUID accountId, @Param("id") UUID id);

    /** Retient l'adresse de livraison ; la même adresse déjà connue est seulement marquée comme réutilisée. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into orders.customer_addresses (shop_id, id, shop_customer_id, area, district, landmark)
            values (:shopId, :id, :customerId, :area, :district, :landmark)
            on conflict (shop_id, shop_customer_id, area, district, landmark)
            do update set use_count = customer_addresses.use_count + 1, last_used_at = now()
            """, nativeQuery = true)
    int rememberAddress(
            @Param("shopId") UUID shopId,
            @Param("id") UUID id,
            @Param("customerId") UUID customerId,
            @Param("area") String area,
            @Param("district") String district,
            @Param("landmark") String landmark);

    /**
     * Recalcule les compteurs depuis les commandes : sûr à répéter, contrairement à un incrément (annulation, reprise
     * d'un paiement en retard).
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            update orders.shop_customers c set
                orders_count = s.cnt, total_spent_amount = s.total, last_order_at = s.last_at
            from (select count(*) filter (where status not in ('CANCELLED', 'REFUNDED')) as cnt,
                         coalesce(sum(total_amount) filter (where status not in ('CANCELLED', 'REFUNDED')), 0) as total,
                         max(created_at) as last_at
                  from orders.orders where shop_id = :shopId and shop_customer_id = :id) s
            where c.shop_id = :shopId and c.id = :id
            """, nativeQuery = true)
    int refreshStats(@Param("shopId") UUID shopId, @Param("id") UUID id);

    /**
     * Efface l'identité portée par les commandes du client : nom, compte, repère de livraison et consentement. Le
     * téléphone devient {@code placeholderPhone}, valeur reconnue comme « effacé » qui garde la contrainte de format.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            update orders.orders set customer_phone = :placeholderPhone, customer_name = null,
                customer_account_id = null, delivery_landmark = null, sms_marketing_consent = false,
                version = version + 1
            where shop_id = :shopId and shop_customer_id = :id
            """, nativeQuery = true)
    int anonymizeOrders(
            @Param("shopId") UUID shopId, @Param("id") UUID id, @Param("placeholderPhone") String placeholderPhone);

    /** Le téléphone gardé avec les utilisations de code promo de ces commandes est effacé de la même façon. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            update orders.promo_code_redemptions set customer_phone = :placeholderPhone
            where shop_id = :shopId and order_id in (
                select id from orders.orders where shop_id = :shopId and shop_customer_id = :id)
            """, nativeQuery = true)
    int anonymizeRedemptions(
            @Param("shopId") UUID shopId, @Param("id") UUID id, @Param("placeholderPhone") String placeholderPhone);

    @Modifying(flushAutomatically = true)
    @Query(
            value = "delete from orders.customer_addresses where shop_id = :shopId and shop_customer_id = :id",
            nativeQuery = true)
    int deleteAddresses(@Param("shopId") UUID shopId, @Param("id") UUID id);

    @Modifying(flushAutomatically = true)
    @Query(
            value = "delete from orders.customer_account_links where shop_id = :shopId and shop_customer_id = :id",
            nativeQuery = true)
    int deleteAccountLinks(@Param("shopId") UUID shopId, @Param("id") UUID id);

    @Modifying(flushAutomatically = true)
    @Query(
            value = "delete from orders.customer_account_links where shop_id = :shopId and account_id = :accountId",
            nativeQuery = true)
    int deleteAccountLinksOf(@Param("shopId") UUID shopId, @Param("accountId") UUID accountId);

    /** Commandes d'une personne encore à son nom, verrouillées : celles de son compte, ou de son numéro sans compte. */
    @Query(value = """
            select id from orders.orders
            where shop_id = :shopId and (customer_account_id = :accountId
                or (customer_account_id is null and customer_phone = cast(:phone as text)))
            order by id limit :max for update
            """, nativeQuery = true)
    List<UUID> lockOrdersOfSubject(
            @Param("shopId") UUID shopId,
            @Param("accountId") UUID accountId,
            @Param("phone") String phone,
            @Param("max") int max);

    /**
     * Verrouille la fiche jusqu'à la fin de la transaction : une commande passée au même instant attend, et ne
     * s'intercale pas entre la vérification des commandes en cours et l'effacement.
     */
    @Query(
            value = "select id from orders.shop_customers where shop_id = :shopId and id = :id for update",
            nativeQuery = true)
    List<UUID> lock(@Param("shopId") UUID shopId, @Param("id") UUID id);

    @Query(
            value = "select id from orders.orders where shop_id = :shopId and shop_customer_id = :id order by id",
            nativeQuery = true)
    List<UUID> findOrderIds(@Param("shopId") UUID shopId, @Param("id") UUID id);

    /**
     * Rattache à la fiche les commandes passées avec son numéro avant l'existence des fiches clients. Le numéro seul
     * les désigne : un compte lié à la fiche ne prouve pas qu'elle est la sienne.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            update orders.orders set shop_customer_id = :id, version = version + 1
            where shop_id = :shopId and shop_customer_id is null and customer_phone = :phone
            """, nativeQuery = true)
    int attachEarlierOrders(@Param("shopId") UUID shopId, @Param("id") UUID id, @Param("phone") String phone);

    /** Supprime les jetons de suivi des commandes du client : ses liens n'ouvrent plus rien. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            delete from orders.order_tracking
            where shop_id = :shopId and order_id in (
                select id from orders.orders where shop_id = :shopId and shop_customer_id = :id)
            """, nativeQuery = true)
    int deleteTrackingTokens(@Param("shopId") UUID shopId, @Param("id") UUID id);

    /** Journal de l'effacement, sans donnée personnelle ; une seule ligne par client. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into orders.customer_erasures (shop_id, id, shop_customer_id, orders_kept, addresses_deleted, erased_at)
            values (:shopId, :id, :customerId, :ordersKept, :addressesDeleted, :now)
            on conflict (shop_id, shop_customer_id) do nothing
            """, nativeQuery = true)
    int logErasure(
            @Param("shopId") UUID shopId,
            @Param("id") UUID id,
            @Param("customerId") UUID customerId,
            @Param("ordersKept") int ordersKept,
            @Param("addressesDeleted") int addressesDeleted,
            @Param("now") Instant now);

    @Query(
            value = "select count(*) from orders.orders where shop_id = :shopId and shop_customer_id = :id",
            nativeQuery = true)
    int countOrders(@Param("shopId") UUID shopId, @Param("id") UUID id);

    /** Les fiches pas encore effacées, par lots. */
    @Query(
            value = "select id from orders.shop_customers where shop_id = :shopId and erased_at is null limit :max",
            nativeQuery = true)
    List<UUID> findIdsToErase(@Param("shopId") UUID shopId, @Param("max") int max);

    /** Commandes sans fiche client (antérieures aux fiches) qui portent encore une identité, par lots. */
    @Query(value = """
            select id from orders.orders
            where shop_id = :shopId and shop_customer_id is null and customer_phone <> :placeholderPhone limit :max
            """, nativeQuery = true)
    List<UUID> findUnattachedOrderIds(
            @Param("shopId") UUID shopId, @Param("placeholderPhone") String placeholderPhone, @Param("max") int max);

    @Modifying(flushAutomatically = true)
    @Query(
            value = "delete from orders.order_tracking where shop_id = :shopId and order_id in (:ids)",
            nativeQuery = true)
    int deleteTrackingTokensOf(@Param("shopId") UUID shopId, @Param("ids") List<UUID> ids);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            update orders.orders set customer_phone = :placeholderPhone, customer_name = null,
                customer_account_id = null, delivery_landmark = null, sms_marketing_consent = false,
                version = version + 1
            where shop_id = :shopId and id in (:ids)
            """, nativeQuery = true)
    int anonymizeOrdersOf(
            @Param("shopId") UUID shopId,
            @Param("ids") List<UUID> ids,
            @Param("placeholderPhone") String placeholderPhone);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            update orders.promo_code_redemptions set customer_phone = :placeholderPhone
            where shop_id = :shopId and order_id in (:ids)
            """, nativeQuery = true)
    int anonymizeRedemptionsOf(
            @Param("shopId") UUID shopId,
            @Param("ids") List<UUID> ids,
            @Param("placeholderPhone") String placeholderPhone);
}
