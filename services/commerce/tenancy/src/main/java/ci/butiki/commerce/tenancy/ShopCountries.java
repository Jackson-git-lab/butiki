package ci.butiki.commerce.tenancy;

import java.util.UUID;

/**
 * Pays des boutiques pour les autres modules (implémenté par le module shop) : devise, langue et fuseau en
 * découlent. Utilisable avec ou sans boutique courante, mais dans une transaction seulement pour la sienne.
 */
public interface ShopCountries {

    /** Le pays de la boutique ; {@link UnknownShopException} si elle n'existe pas. */
    Country of(UUID shopId);
}
