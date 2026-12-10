package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopFilter;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;
import org.hibernate.annotations.Filter;

/** Options de livraison d'une boutique. Absentes en base : valeurs de {@link #defaults}. */
@Entity
@Table(name = "delivery_settings", schema = "orders")
@Filter(name = ShopFilter.NAME)
public class DeliverySettings {

    @Id
    private UUID shopId;

    private boolean pickupEnabled;
    private boolean cashOnDeliveryEnabled;
    private Long freeShippingFromAmount;

    /** Null tant que la ligne n'existe pas : Spring Data sait ainsi qu'elle est nouvelle. */
    @Version
    private Long version;

    protected DeliverySettings() {}

    /** Retrait proposé, paiement à la livraison désactivé, livraison jamais offerte. */
    static DeliverySettings defaults(UUID shopId) {
        DeliverySettings settings = new DeliverySettings();
        settings.shopId = shopId;
        settings.pickupEnabled = true;
        return settings;
    }

    void apply(DeliveryOptionsRequest request) {
        this.pickupEnabled = request.pickup();
        this.cashOnDeliveryEnabled = request.cashOnDelivery();
        this.freeShippingFromAmount = request.freeShippingFromAmount();
    }

    /** Livraison offerte pour ce montant d'articles. */
    boolean isFreeFor(long subtotalAmount) {
        return freeShippingFromAmount != null && subtotalAmount >= freeShippingFromAmount;
    }

    public boolean isPickupEnabled() {
        return pickupEnabled;
    }

    public boolean isCashOnDeliveryEnabled() {
        return cashOnDeliveryEnabled;
    }

    public Long getFreeShippingFromAmount() {
        return freeShippingFromAmount;
    }
}
