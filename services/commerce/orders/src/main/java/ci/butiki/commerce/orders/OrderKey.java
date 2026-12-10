package ci.butiki.commerce.orders;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Clé d'une commande : {@code (shop_id, id)}, la boutique en tête (docs/donnees.md). */
public class OrderKey implements Serializable {

    private UUID shopId;
    private UUID id;

    protected OrderKey() {}

    public OrderKey(UUID shopId, UUID id) {
        this.shopId = shopId;
        this.id = id;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof OrderKey other && Objects.equals(shopId, other.shopId) && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(shopId, id);
    }
}
