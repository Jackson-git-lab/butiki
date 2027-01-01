package ci.butiki.commerce.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.Objects;
import java.util.UUID;

/**
 * Où et comment la commande est remise : à domicile (commune, quartier, repère) ou en retrait à la boutique. La
 * zone et le délai sont copiés au moment de l'achat, comme les prix : modifier les réglages de livraison ensuite ne
 * change pas une commande déjà passée.
 */
@Embeddable
public class DeliveryAddress {

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_method")
    private DeliveryQuote.Method method;

    @Column(name = "delivery_area")
    private String area;

    @Column(name = "delivery_district")
    private String district;

    @Column(name = "delivery_landmark")
    private String landmark;

    @Column(name = "delivery_zone_name")
    private String zoneName;

    @Column(name = "delivery_delay")
    private String delay;

    /** Point de retrait choisi, copié à l'achat ; null pour un retrait à la boutique. */
    @Column(name = "pickup_point_id")
    private UUID pickupPointId;

    @Column(name = "pickup_name")
    private String pickupName;

    @Column(name = "pickup_address")
    private String pickupAddress;

    protected DeliveryAddress() {}

    private DeliveryAddress(
            DeliveryQuote.Method method, String area, String district, String landmark, String zoneName, String delay) {
        this.method = method;
        this.area = area;
        this.district = district;
        this.landmark = landmark;
        this.zoneName = zoneName;
        this.delay = delay;
    }

    public static DeliveryAddress home(String area, String district, String landmark, String zoneName, String delay) {
        if (area == null || area.isBlank() || district == null || district.isBlank()) {
            throw new IllegalArgumentException("Une livraison à domicile a une commune et un quartier");
        }
        return new DeliveryAddress(DeliveryQuote.Method.HOME, area, district, landmark, zoneName, delay);
    }

    public static DeliveryAddress pickup() {
        return new DeliveryAddress(DeliveryQuote.Method.PICKUP, null, null, null, null, null);
    }

    static DeliveryAddress pickup(PickupPoint point) {
        DeliveryAddress address = pickup();
        address.pickupPointId = point.getId();
        address.pickupName = point.getName();
        address.pickupAddress = point.fullAddress();
        return address;
    }

    public DeliveryQuote.Method getMethod() {
        return method;
    }

    public String getArea() {
        return area;
    }

    public String getDistrict() {
        return district;
    }

    public String getLandmark() {
        return landmark;
    }

    public String getZoneName() {
        return zoneName;
    }

    public String getDelay() {
        return delay;
    }

    public UUID getPickupPointId() {
        return pickupPointId;
    }

    public String getPickupName() {
        return pickupName;
    }

    public String getPickupAddress() {
        return pickupAddress;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof DeliveryAddress other
                && method == other.method
                && Objects.equals(area, other.area)
                && Objects.equals(district, other.district)
                && Objects.equals(landmark, other.landmark)
                && Objects.equals(zoneName, other.zoneName)
                && Objects.equals(delay, other.delay)
                && Objects.equals(pickupPointId, other.pickupPointId)
                && Objects.equals(pickupName, other.pickupName)
                && Objects.equals(pickupAddress, other.pickupAddress);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                method, area, district, landmark, zoneName, delay, pickupPointId, pickupName, pickupAddress);
    }
}
