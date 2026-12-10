package ci.butiki.commerce.shop;

import java.util.UUID;

/**
 * Publié après l'enregistrement d'une nouvelle apparence : le cache de la vitrine pour cette boutique est à
 * vider.
 */
public record ShopAppearanceChanged(UUID shopId, String slug, int revision) {}
