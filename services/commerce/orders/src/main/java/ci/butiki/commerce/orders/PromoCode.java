package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * Code promo d'une boutique. La devise est celle de la boutique, copiée à la création. Le compteur d'utilisations
 * n'est jamais écrit par l'entité : il ne change que par les requêtes atomiques de {@link PromoCodeRepository}, pour
 * qu'une modification du commerçant n'écrase pas une commande qui vient d'arriver.
 */
@Entity
@Table(name = "promo_codes", schema = "orders")
@IdClass(PromoCodeKey.class)
@Filter(name = ShopFilter.NAME)
public class PromoCode {

    @Id
    @Column(name = "shop_id")
    private UUID shopId;

    @Id
    @Column(name = "id")
    private UUID id;

    private String code;

    @Enumerated(EnumType.STRING)
    private PromoKind kind;

    private Integer percentOff;
    private Long amountOff;
    private Long maxDiscountAmount;
    private String currency;
    private long minOrderAmount;
    private Instant startsAt;
    private Instant endsAt;
    private Integer maxUses;
    private Integer maxUsesPerCustomer;

    @Column(updatable = false)
    private int usedCount;

    private boolean active;

    /** Null tant que le code n'est pas enregistré. */
    @Version
    private Long version;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    protected PromoCode() {}

    PromoCode(UUID shopId, String currency, Terms terms, boolean active) {
        this.shopId = shopId;
        this.id = Ids.next();
        this.currency = currency;
        this.usedCount = 0;
        this.active = active;
        apply(terms, true);
    }

    /** Ce que le commerçant règle, une fois validé par {@link PromoCodes}. */
    record Terms(
            String code,
            PromoKind kind,
            Integer percentOff,
            Long amountOff,
            Long maxDiscountAmount,
            long minOrderAmount,
            Instant startsAt,
            Instant endsAt,
            Integer maxUses,
            Integer maxUsesPerCustomer) {}

    /** @param withIdentity le code et sa nature ne changent plus une fois le code utilisé */
    void apply(Terms terms, boolean withIdentity) {
        if (withIdentity) {
            this.code = terms.code();
            this.kind = terms.kind();
        }
        this.percentOff = terms.percentOff();
        this.amountOff = terms.amountOff();
        this.maxDiscountAmount = terms.maxDiscountAmount();
        this.minOrderAmount = terms.minOrderAmount();
        this.startsAt = terms.startsAt();
        this.endsAt = terms.endsAt();
        this.maxUses = terms.maxUses();
        this.maxUsesPerCustomer = terms.maxUsesPerCustomer();
    }

    void setActive(boolean active) {
        this.active = active;
    }

    /** Statut vu par le commerçant : terminé, désactivé, programmé ou en cours (dans cet ordre de priorité). */
    Status statusAt(Instant now) {
        if (endsAt != null && !endsAt.isAfter(now)) {
            return Status.EXPIRED;
        }
        if (!active) {
            return Status.INACTIVE;
        }
        return startsAt.isAfter(now) ? Status.SCHEDULED : Status.ACTIVE;
    }

    public enum Status {
        ACTIVE,
        SCHEDULED,
        EXPIRED,
        INACTIVE
    }

    public UUID getShopId() {
        return shopId;
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public PromoKind getKind() {
        return kind;
    }

    public Integer getPercentOff() {
        return percentOff;
    }

    public Long getAmountOff() {
        return amountOff;
    }

    public Long getMaxDiscountAmount() {
        return maxDiscountAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public long getMinOrderAmount() {
        return minOrderAmount;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public Integer getMaxUses() {
        return maxUses;
    }

    public Integer getMaxUsesPerCustomer() {
        return maxUsesPerCustomer;
    }

    public int getUsedCount() {
        return usedCount;
    }

    public boolean isActive() {
        return active;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
