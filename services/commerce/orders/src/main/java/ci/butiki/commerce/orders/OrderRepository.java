package ci.butiki.commerce.orders;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Lit et écrit les commandes de la boutique courante (filtre Hibernate et Row-Level Security). */
interface OrderRepository extends JpaRepository<Order, OrderKey> {

    Optional<Order> findByIdempotencyKey(UUID idempotencyKey);

    /** Commandes passées par un compte, les plus récentes d'abord. */
    Page<Order> findByCustomerAccountIdOrderByCreatedAtDescIdDesc(UUID customerAccountId, Pageable pageable);

    /** Adresses de livraison des commandes d'un compte, sans doublon, la dernière utilisée d'abord. */
    @Query("""
            select new ci.butiki.commerce.orders.BuyerAddress(
                o.delivery.area, o.delivery.district, o.delivery.landmark)
            from CustomerOrder o
            where o.customerAccountId = :accountId
              and o.delivery.method = :home
            group by o.delivery.area, o.delivery.district, o.delivery.landmark
            order by max(o.createdAt) desc
            """)
    List<BuyerAddress> recentAddresses(
            @Param("accountId") UUID accountId, @Param("home") DeliveryQuote.Method home, Limit limit);

    /** Commandes d'un client, les plus récentes d'abord. */
    Page<Order> findByShopCustomerIdOrderByCreatedAtDescIdDesc(UUID shopCustomerId, Pageable pageable);

    /** Des commandes de la boutique courante sont-elles dans l'un de ces statuts ? */
    boolean existsByStatusIn(Collection<OrderStatus> statuses);

    boolean existsByIdInAndStatusIn(Collection<UUID> ids, Collection<OrderStatus> statuses);

    /** Commandes désignées, dans la boutique courante. */
    List<Order> findByIdIn(Collection<UUID> ids);

    /** Commandes de ces fiches clients, dans la boutique courante. */
    List<Order> findByShopCustomerIdIn(Collection<UUID> shopCustomerIds);

    /** Commandes de ce numéro qu'aucune fiche ne porte, dans la boutique courante. */
    List<Order> findByShopCustomerIdIsNullAndCustomerPhone(String customerPhone);

    boolean existsByShopCustomerIdAndStatusIn(UUID shopCustomerId, Collection<OrderStatus> statuses);

    Page<Order> findByStatus(OrderStatus status, Pageable pageable);

    /**
     * Ventes du jour et de la semaine en une lecture. Une vente est une commande ni annulée ni remboursée ; payée en
     * ligne, elle ne compte qu'une fois payée (en attente de paiement, elle peut encore expirer). Le filtre
     * Hibernate limite à la boutique courante.
     */
    @Query("""
            select new ci.butiki.commerce.orders.SalesFigures(
                count(case when o.createdAt >= :dayStart then 1 end),
                coalesce(sum(case when o.createdAt >= :dayStart then o.totalAmount end), 0L),
                count(o),
                coalesce(sum(o.totalAmount), 0L))
            from CustomerOrder o
            where o.createdAt >= :weekStart
              and o.status not in (ci.butiki.commerce.orders.OrderStatus.CANCELLED,
                                   ci.butiki.commerce.orders.OrderStatus.REFUNDED)
              and (o.status <> ci.butiki.commerce.orders.OrderStatus.PENDING_PAYMENT
                   or o.paymentMethod = ci.butiki.commerce.orders.PaymentMethod.CASH_ON_DELIVERY)
            """)
    SalesFigures salesSince(@Param("dayStart") Instant dayStart, @Param("weekStart") Instant weekStart);

    /**
     * Commandes « à traiter », par statut : celles que le back-office liste dans son onglet du même nom. En attente
     * de paiement, seules celles à payer à la livraison en font partie (en ligne, c'est au client d'agir).
     */
    @Query("""
            select new ci.butiki.commerce.orders.StatusCount(o.status, count(o))
            from CustomerOrder o
            where o.status in (ci.butiki.commerce.orders.OrderStatus.PAID,
                               ci.butiki.commerce.orders.OrderStatus.PREPARING)
               or (o.status = ci.butiki.commerce.orders.OrderStatus.PENDING_PAYMENT
                   and o.paymentMethod = ci.butiki.commerce.orders.PaymentMethod.CASH_ON_DELIVERY)
            group by o.status
            """)
    List<StatusCount> countToHandle();
}
