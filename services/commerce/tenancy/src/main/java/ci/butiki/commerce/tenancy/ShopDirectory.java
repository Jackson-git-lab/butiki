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

    /** Domaine personnalisé sur lequel renvoyer les clients, lu dans la base ; vide sans domaine servi. */
    default Optional<String> primaryHostOf(UUID shopId) {
        return Optional.empty();
    }

    /** Nom affiché de la boutique, si elle existe. */
    default Optional<String> nameOf(UUID shopId) {
        return Optional.empty();
    }

    /** Profil de la boutique, si elle existe. */
    default Optional<ShopProfile> profileOf(UUID shopId) {
        return Optional.empty();
    }

    /** La boutique est fermée : plus rien ne s'y ajoute. */
    default boolean isClosed(UUID shopId) {
        return false;
    }

    /**
     * Retient la boutique ouverte jusqu'à la fin de la transaction en cours : une fermeture attend qu'elle se termine,
     * et voit ce qu'elle a écrit. Faux si la boutique est déjà fermée.
     */
    default boolean holdOpen(UUID shopId) {
        return true;
    }
}
