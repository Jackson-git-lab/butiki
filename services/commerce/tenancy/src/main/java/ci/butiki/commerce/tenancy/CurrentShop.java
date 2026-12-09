package ci.butiki.commerce.tenancy;

import java.util.UUID;
import java.util.function.Supplier;

/** Valeur du paramètre {@code shopId} du filtre Hibernate, lue au moment de chaque requête SQL. */
public class CurrentShop implements Supplier<UUID> {

    @Override
    public UUID get() {
        return ShopContext.require();
    }
}
