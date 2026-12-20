package ci.butiki.commerce.orders;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Clé d'une adresse de client : {@code (shop_id, id)}. */
public class CustomerAddressKey implements Serializable {

    private UUID shopId;
    private UUID id;

    protected CustomerAddressKey() {}

    @Override
    public boolean equals(Object o) {
        return o instanceof CustomerAddressKey other
                && Objects.equals(shopId, other.shopId)
                && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(shopId, id);
    }
}
