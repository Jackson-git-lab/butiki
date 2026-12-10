package ci.butiki.commerce.catalog;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Clé des tables du catalogue : {@code (shop_id, id)}, la boutique en tête (docs/donnees.md). */
public class ShopScopedId implements Serializable {

    private UUID shopId;
    private UUID id;

    protected ShopScopedId() {}

    public ShopScopedId(UUID shopId, UUID id) {
        this.shopId = shopId;
        this.id = id;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ShopScopedId other && Objects.equals(shopId, other.shopId) && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(shopId, id);
    }
}
