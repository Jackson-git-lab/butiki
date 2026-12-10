package ci.butiki.commerce.shop;

/**
 * Apparence envoyée par le back-office.
 *
 * @param template nouveau modèle, ou {@code null} pour garder l'actuel
 */
record AppearanceRequest(ShopTemplate template, ShopTheme theme) {}
