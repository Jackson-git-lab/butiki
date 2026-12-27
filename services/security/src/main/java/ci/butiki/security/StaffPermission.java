package ci.butiki.security;

/**
 * Ce qu'un employé peut faire dans sa boutique (claim {@code shop_permissions} du jeton).
 *
 * <p>Il n'existe volontairement aucune permission sur l'argent, l'équipe, l'apparence ou la publication : ces routes
 * restent au propriétaire ({@link ShopAccess#owns}).
 */
public enum StaffPermission {
    ORDERS,
    CATALOG,
    CUSTOMERS,
    DELIVERY,
    PROMOTIONS,
    STATS
}
