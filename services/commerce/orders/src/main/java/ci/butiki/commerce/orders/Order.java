package ci.butiki.commerce.orders;

import ci.butiki.commerce.payment.OnlineCharge;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Currency;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * Une commande, ses lignes et l'historique de ses statuts. Le statut ne change que par
 * {@link #changeStatus}, qui applique les règles de {@link OrderStatus} et ajoute une ligne à l'historique.
 */
// « Order » est un mot réservé de JPQL : l'entité porte un autre nom dans les requêtes.
@Entity(name = "CustomerOrder")
@Table(name = "orders", schema = "orders")
@IdClass(OrderKey.class)
@Filter(name = ShopFilter.NAME)
public class Order {

    @Id
    @Column(name = "shop_id")
    private UUID shopId;

    @Id
    @Column(name = "id")
    private UUID id;

    private String number;

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;

    private UUID customerAccountId;
    private UUID shopCustomerId;
    private String customerPhone;
    private String customerName;

    @Embedded
    private DeliveryAddress delivery;

    private boolean smsMarketingConsent;
    private UUID idempotencyKey;
    private String requestHash;

    private long subtotalAmount;
    private long deliveryAmount;
    private long discountAmount;
    private String promoCode;
    private long totalAmount;
    private long paymentFeeAmount;
    private long payableAmount;

    private Integer collectionRateBps;
    private Integer payoutRateBps;
    private String currency;

    /** Paiement en ligne traité : celui qui a payé la commande ou, sinon, le premier refusé. */
    private UUID paymentId;

    private boolean paidLate;

    @ElementCollection(fetch = FetchType.EAGER)
    @BatchSize(size = 100)
    @CollectionTable(
            name = "order_lines",
            schema = "orders",
            joinColumns = {
                @JoinColumn(name = "shop_id", referencedColumnName = "shop_id"),
                @JoinColumn(name = "order_id", referencedColumnName = "id")
            })
    @OrderColumn(name = "position")
    private List<OrderLine> lines = new ArrayList<>();

    // Ajout seul : avec @OrderColumn, Hibernate insère la nouvelle ligne sans réécrire les précédentes.
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "order_status_changes",
            schema = "orders",
            joinColumns = {
                @JoinColumn(name = "shop_id", referencedColumnName = "shop_id"),
                @JoinColumn(name = "order_id", referencedColumnName = "id")
            })
    @OrderColumn(name = "position")
    private List<StatusChange> history = new ArrayList<>();

    /** Null tant que la commande n'est pas enregistrée : Spring Data sait ainsi qu'elle est nouvelle. */
    @Version
    private Long version;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    protected Order() {}

    public Order(
            UUID shopId,
            String number,
            PaymentMethod paymentMethod,
            Customer customer,
            List<OrderLine> lines,
            long deliveryAmount,
            Currency currency,
            Instant now) {
        this(shopId, number, paymentMethod, customer, lines, deliveryAmount, currency, null, false, null, null, now);
    }

    public Order(
            UUID shopId,
            String number,
            PaymentMethod paymentMethod,
            Customer customer,
            List<OrderLine> lines,
            long deliveryAmount,
            Currency currency,
            DeliveryAddress delivery,
            boolean smsMarketingConsent,
            UUID idempotencyKey,
            String requestHash,
            Instant now) {
        this(
                shopId,
                number,
                paymentMethod,
                customer,
                lines,
                deliveryAmount,
                currency,
                delivery,
                smsMarketingConsent,
                idempotencyKey,
                requestHash,
                0,
                null,
                now);
    }

    /**
     * @param discountAmount remise du code promo, déduite du sous-total (jamais de la livraison) ; 0 sans code
     * @param promoCode code promo utilisé ; null sans code
     */
    public Order(
            UUID shopId,
            String number,
            PaymentMethod paymentMethod,
            Customer customer,
            List<OrderLine> lines,
            long deliveryAmount,
            Currency currency,
            DeliveryAddress delivery,
            boolean smsMarketingConsent,
            UUID idempotencyKey,
            String requestHash,
            long discountAmount,
            String promoCode,
            Instant now) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Une commande a au moins une ligne");
        }
        if (deliveryAmount < 0) {
            throw new IllegalArgumentException("Frais de livraison négatifs");
        }
        this.shopId = Objects.requireNonNull(shopId);
        this.id = Ids.next();
        this.number = Objects.requireNonNull(number);
        this.paymentMethod = Objects.requireNonNull(paymentMethod);
        this.customerAccountId = customer.accountId();
        this.customerPhone = customer.phone();
        this.customerName = customer.name();
        this.delivery = delivery;
        this.smsMarketingConsent = smsMarketingConsent;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.lines = new ArrayList<>(lines);
        this.subtotalAmount = lines.stream().mapToLong(OrderLine::amount).sum();
        if (discountAmount < 0 || discountAmount > subtotalAmount) {
            throw new IllegalArgumentException("Remise hors de 0 et du sous-total");
        }
        this.deliveryAmount = deliveryAmount;
        this.discountAmount = discountAmount;
        this.promoCode = promoCode;
        this.totalAmount = subtotalAmount - discountAmount + deliveryAmount;
        this.payableAmount = totalAmount;
        this.currency = currency.getCurrencyCode();
        this.status = OrderStatus.PENDING_PAYMENT;
        this.history.add(new StatusChange(null, status, null, Actor.CUSTOMER, now));
    }

    /**
     * Passe la commande au statut {@code target}, ou lève {@link IllegalTransitionException} sans rien changer.
     *
     * @param reason pourquoi, pour l'historique (raison d'annulation, par exemple) ; peut être null
     */
    public void changeStatus(OrderStatus target, Actor actor, String reason, Instant now) {
        if (!status.canBecome(target, paymentMethod)) {
            throw new IllegalTransitionException(id, status, target);
        }
        history.add(new StatusChange(status, target, reason, actor, now));
        status = target;
    }

    /** Annulée parce que sa réservation a expiré sans paiement : la seule annulation qu'un paiement peut reprendre. */
    boolean isCancelledForLackOfPayment() {
        return status == OrderStatus.CANCELLED
                && CancellationReason.PAYMENT_EXPIRED
                        .name()
                        .equals(history.getLast().getReason());
    }

    /** Remboursée avec un transfert demandé depuis le magasin de la boutique. */
    boolean isRefundedFromStore() {
        return status == OrderStatus.REFUNDED
                && RefundMode.TRANSFER_FROM_STORE
                        .name()
                        .equals(history.getLast().getReason());
    }

    /** Paiement arrivé après l'annulation, stock repris : la commande est payée. */
    void resume(Instant now) {
        if (!isCancelledForLackOfPayment()) {
            throw new IllegalTransitionException(id, status, OrderStatus.PAID);
        }
        history.add(new StatusChange(status, OrderStatus.PAID, null, Actor.SYSTEM, now));
        status = OrderStatus.PAID;
    }

    /** Rattache la commande à la fiche de son client ; à faire avant l'enregistrement. */
    void attachTo(UUID shopCustomerId) {
        this.shopCustomerId = shopCustomerId;
    }

    /** Retient le paiement traité. */
    void recordPayment(UUID paymentId, boolean late) {
        this.paymentId = paymentId;
        this.paidLate = late;
    }

    /** Ajoute les frais du paiement en ligne ; {@code totalAmount} reste ce que reçoit le commerçant. */
    void charge(OnlineCharge charge) {
        if (!paymentMethod.isOnline() || charge.payableAmount() != totalAmount + charge.feeAmount()) {
            throw new IllegalArgumentException("Frais incohérents avec la commande");
        }
        this.paymentFeeAmount = charge.feeAmount();
        this.payableAmount = charge.payableAmount();
        this.collectionRateBps = charge.collectionRateBps();
        this.payoutRateBps = charge.payoutRateBps();
    }

    public UUID getShopId() {
        return shopId;
    }

    public UUID getId() {
        return id;
    }

    public String getNumber() {
        return number;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    /** Null pour une commande antérieure aux fiches clients. */
    public UUID getShopCustomerId() {
        return shopCustomerId;
    }

    public Customer getCustomer() {
        return new Customer(customerAccountId, customerPhone, customerName);
    }

    public List<OrderLine> getLines() {
        return Collections.unmodifiableList(lines);
    }

    public List<StatusChange> getHistory() {
        return Collections.unmodifiableList(history);
    }

    /** Adresse ou retrait ; null pour une commande enregistrée sans adresse. */
    public DeliveryAddress getDelivery() {
        return delivery;
    }

    public boolean isSmsMarketingConsent() {
        return smsMarketingConsent;
    }

    public UUID getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public long getSubtotalAmount() {
        return subtotalAmount;
    }

    public long getDeliveryAmount() {
        return deliveryAmount;
    }

    /** Remise du code promo ; 0 sans code. */
    public long getDiscountAmount() {
        return discountAmount;
    }

    /** Null sans code promo. */
    public String getPromoCode() {
        return promoCode;
    }

    public long getTotalAmount() {
        return totalAmount;
    }

    public long getPaymentFeeAmount() {
        return paymentFeeAmount;
    }

    /** Ce que paie le client : le total et les frais de paiement. */
    public long getPayableAmount() {
        return payableAmount;
    }

    /** Null sans paiement en ligne traité. */
    public UUID getPaymentId() {
        return paymentId;
    }

    public boolean isPaidLate() {
        return paidLate;
    }

    /** Null sans paiement en ligne. */
    public Integer getCollectionRateBps() {
        return collectionRateBps;
    }

    /** Null sans paiement en ligne. */
    public Integer getPayoutRateBps() {
        return payoutRateBps;
    }

    public String getCurrency() {
        return currency;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
