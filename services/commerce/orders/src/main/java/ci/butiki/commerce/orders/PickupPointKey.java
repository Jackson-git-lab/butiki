package ci.butiki.commerce.orders;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Clé d'un point de retrait : {@code (shop_id, id)}, la boutique en tête (docs/donnees.md). */
public class PickupPointKey implements Serializable {

    private UUID shopId;
    private UUID id;

    protected PickupPointKey() {}

    public PickupPointKey(UUID shopId, UUID id) {
        this.shopId = shopId;
        this.id = id;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PickupPointKey other
                && Objects.equals(shopId, other.shopId)
                && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(shopId, id);
    }
}
