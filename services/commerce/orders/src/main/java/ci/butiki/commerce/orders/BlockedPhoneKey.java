package ci.butiki.commerce.orders;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Clé d'un numéro bloqué : {@code (shop_id, id)}, la boutique en tête (docs/donnees.md). */
public class BlockedPhoneKey implements Serializable {

    private UUID shopId;
    private UUID id;

    protected BlockedPhoneKey() {}

    public BlockedPhoneKey(UUID shopId, UUID id) {
        this.shopId = shopId;
        this.id = id;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof BlockedPhoneKey other
                && Objects.equals(shopId, other.shopId)
                && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(shopId, id);
    }
}
