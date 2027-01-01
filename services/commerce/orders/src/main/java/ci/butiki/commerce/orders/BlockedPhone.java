package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Filter;

/** Numéro dont la boutique refuse les commandes. Écrit seulement par {@link BlockedPhoneRepository#insert}. */
@Entity
@Table(name = "blocked_phones", schema = "orders")
@IdClass(BlockedPhoneKey.class)
@Filter(name = ShopFilter.NAME)
public class BlockedPhone {

    @Id
    @Column(name = "shop_id")
    private UUID shopId;

    @Id
    @Column(name = "id")
    private UUID id;

    private String phone;

    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    protected BlockedPhone() {}

    BlockedPhone(UUID shopId, UUID id, String phone, Instant createdAt) {
        this.shopId = shopId;
        this.id = id;
        this.phone = phone;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getPhone() {
        return phone;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
