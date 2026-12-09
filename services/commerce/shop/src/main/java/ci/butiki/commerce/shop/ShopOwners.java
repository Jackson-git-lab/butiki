package ci.butiki.commerce.shop;

import java.util.UUID;

/** Rôles de boutique, tenus par le service Identité. */
public interface ShopOwners {

    /**
     * Fait du compte connecté le propriétaire de la boutique. Idempotent.
     *
     * @throws ShopRejectedException {@code LIMIT_REACHED} si le compte possède déjà assez de boutiques
     */
    void claim(UUID shopId);
}
