package ci.butiki.commerce.orders;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Les commandes de la boutique courante, côté commerçant : liste, détail et changement de statut.
 *
 * <p>Le commerçant fait avancer la commande (préparation, expédition, remise) ou l'annule, et la rembourse par une
 * demande à part. Le paiement reste réservé aux traitements automatiques.
 */
@Service
public class MerchantOrders {

    private static final int MAX_PAGE_SIZE = 100;

    /** Statuts que le commerçant peut donner lui-même. */
    static final Set<OrderStatus> MERCHANT_TARGETS =
            EnumSet.of(OrderStatus.PREPARING, OrderStatus.SHIPPED, OrderStatus.DELIVERED, OrderStatus.CANCELLED);

    private final Orders orders;
    private final OrderRepository repository;

    private final BlockedPhones blockedPhones;

    MerchantOrders(Orders orders, OrderRepository repository, BlockedPhones blockedPhones) {
        this.orders = orders;
        this.repository = repository;
        this.blockedPhones = blockedPhones;
    }

    /** Les plus récentes d'abord ; sans statut, toutes. */
    @Transactional(readOnly = true)
    public OrderPage list(OrderStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.clamp(size, 1, MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        Page<Order> found = status == null ? repository.findAll(pageable) : repository.findByStatus(status, pageable);
        return new OrderPage(
                found.getContent().stream().map(OrderSummary::of).toList(),
                found.getNumber(),
                found.getSize(),
                found.getTotalElements(),
                found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public OrderDetail get(UUID orderId) {
        return detail(orders.get(orderId));
    }

    /**
     * Donne son nouveau statut à la commande. Redemander le statut qu'elle a déjà ne change rien (pas de second
     * événement) ; une transition interdite lève {@link IllegalTransitionException}.
     */
    @Transactional
    public OrderDetail changeStatus(UUID orderId, OrderStatus target) {
        Order order = orders.get(orderId);
        if (order.getStatus() == target && MERCHANT_TARGETS.contains(target)) {
            return detail(order);
        }
        if (!MERCHANT_TARGETS.contains(target) || !order.getStatus().canBecome(target, order.getPaymentMethod())) {
            throw new IllegalTransitionException(orderId, order.getStatus(), target);
        }
        Order changed = target == OrderStatus.CANCELLED
                ? orders.cancel(orderId, CancellationReason.MERCHANT, Actor.MERCHANT)
                : orders.changeStatus(orderId, target, Actor.MERCHANT);
        return detail(changed);
    }

    /**
     * Rembourse la commande payée : voir {@link Orders#refund}. Un remboursement redemandé rend la commande sans rien
     * changer.
     */
    @Transactional
    public OrderDetail refund(UUID orderId, RefundRequest request) {
        return detail(orders.refund(orderId, request, Actor.MERCHANT));
    }

    private OrderDetail detail(Order order) {
        Set<OrderStatus> next = order.getStatus().next(order.getPaymentMethod()).stream()
                .filter(MERCHANT_TARGETS::contains)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(OrderStatus.class)));
        return OrderDetail.of(
                order, next, blockedPhones.idOf(order.getCustomer().phone()));
    }
}
