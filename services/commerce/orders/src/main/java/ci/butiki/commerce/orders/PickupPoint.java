package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/** Point où le client peut retirer sa commande. */
@Entity
@Table(name = "pickup_points", schema = "orders")
@IdClass(PickupPointKey.class)
@Filter(name = ShopFilter.NAME)
public class PickupPoint {

    @Id
    @Column(name = "shop_id")
    private UUID shopId;

    @Id
    @Column(name = "id")
    private UUID id;

    private String name;
    private String area;
    private String address;
    private String hours;
    private String phone;
    private boolean active;
    private int position;

    @Version
    private Long version;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    protected PickupPoint() {}

    PickupPoint(UUID shopId, int position, PickupPointRequest request) {
        this.shopId = shopId;
        this.id = Ids.next();
        this.position = position;
        apply(request);
    }

    /** Remplace tout ; la requête est déjà vérifiée. */
    void apply(PickupPointRequest request) {
        this.name = PickupPointRequest.clean(request.name());
        this.area = PickupPointRequest.clean(request.area());
        this.address = PickupPointRequest.clean(request.address());
        this.hours = PickupPointRequest.clean(request.hours());
        this.phone = PickupPointRequest.clean(request.phone());
        this.active = request.active() == null || request.active();
    }

    /** Adresse complète, telle qu'elle est copiée sur la commande. */
    String fullAddress() {
        return area == null ? address : address + ", " + area;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getArea() {
        return area;
    }

    public String getAddress() {
        return address;
    }

    public String getHours() {
        return hours;
    }

    public String getPhone() {
        return phone;
    }

    public boolean isActive() {
        return active;
    }

    int getPosition() {
        return position;
    }
}
