package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/** Zone de livraison à domicile : un prix et un délai pour toutes ses communes. */
@Entity
@Table(name = "delivery_zones", schema = "orders")
@IdClass(ZoneKey.class)
@Filter(name = ShopFilter.NAME)
public class DeliveryZone {

    @Id
    @Column(name = "shop_id")
    private UUID shopId;

    @Id
    @Column(name = "id")
    private UUID id;

    private String name;
    private long feeAmount;
    private String delay;

    @ElementCollection(fetch = FetchType.EAGER)
    @BatchSize(size = 100)
    @CollectionTable(
            name = "delivery_zone_areas",
            schema = "orders",
            joinColumns = {
                @JoinColumn(name = "shop_id", referencedColumnName = "shop_id"),
                @JoinColumn(name = "zone_id", referencedColumnName = "id")
            })
    @OrderColumn(name = "position")
    private List<DeliveryArea> areas = new ArrayList<>();

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    protected DeliveryZone() {}

    DeliveryZone(UUID shopId, ZoneRequest request) {
        this.shopId = shopId;
        this.id = Ids.next();
        apply(request);
    }

    /** Remplace nom, communes, prix et délai ; la requête est déjà vérifiée. */
    void apply(ZoneRequest request) {
        this.name = request.name().strip();
        this.feeAmount = request.feeAmount();
        this.delay = request.delay().strip();
        this.areas.clear();
        request.areas().forEach(area -> areas.add(new DeliveryArea(area)));
    }

    boolean covers(String areaKey) {
        return areas.stream().anyMatch(area -> area.getNameKey().equals(areaKey));
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public long getFeeAmount() {
        return feeAmount;
    }

    public String getDelay() {
        return delay;
    }

    public List<DeliveryArea> getAreas() {
        return Collections.unmodifiableList(areas);
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
