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

/** Adresse de livraison à domicile déjà utilisée par un client ; lue seulement, écrite par les requêtes du dépôt. */
@Entity
@Table(name = "customer_addresses", schema = "orders")
@IdClass(CustomerAddressKey.class)
@Filter(name = ShopFilter.NAME)
public class CustomerAddress {

    @Id
    @Column(name = "shop_id")
    private UUID shopId;

    @Id
    @Column(name = "id")
    private UUID id;

    private UUID shopCustomerId;
    private String area;
    private String district;
    private String landmark;
    private int useCount;
    private Instant lastUsedAt;

    protected CustomerAddress() {}

    public UUID getId() {
        return id;
    }

    public String getArea() {
        return area;
    }

    public String getDistrict() {
        return district;
    }

    /** Chaîne vide sans repère. */
    public String getLandmark() {
        return landmark;
    }

    public int getUseCount() {
        return useCount;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }
}
