package ci.butiki.commerce.tenancy;

import java.util.UUID;

/**
 * Publié dans la transaction qui crée une boutique, après l'attribution du rôle de propriétaire. Un écouteur qui
 * échoue annule la création : le module abonnements s'en sert pour ouvrir l'essai.
 */
public record ShopCreated(UUID shopId, UUID ownerAccountId, Country country) {}
