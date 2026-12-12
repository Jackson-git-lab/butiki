package ci.butiki.commerce.tenancy;

import java.util.Optional;
import java.util.UUID;

/**
 * Annuaire des boutiques pour les autres modules (implémenté par le module shop) : ils n'ont pas à lire ses
 * tables (ADR 0003).
 */
public interface ShopDirectory {

    /** La boutique de cette adresse, si elle est en ligne. */
    Optional<UUID> publishedShopId(String slug);

    /** Adresse de la boutique, si elle existe. */
    Optional<String> slugOf(UUID shopId);

    /** Nom affiché de la boutique, si elle existe. */
    default Optional<String> nameOf(UUID shopId) {
        return Optional.empty();
    }

    /** Profil de la boutique, si elle existe. */
    default Optional<ShopProfile> profileOf(UUID shopId) {
        return Optional.empty();
    }
}
