package ci.butiki.identity.account;

/**
 * Rôles de l'autorisation (RBAC).
 *
 * <p>Trois portées : {@code CUSTOMER} appartient à tout compte ; {@code SHOP_OWNER} et {@code SHOP_STAFF} valent pour
 * une boutique précise ({@link ShopMembership}) ; {@code SUPPORT} et {@code ADMIN} sont réservés à l'équipe Butiki
 * ({@link Account#platformRole()}).
 */
public enum Role {
    /** Achète, suit ses commandes. */
    CUSTOMER,
    /** Gère toute sa boutique, y compris l'abonnement et l'équipe. */
    SHOP_OWNER,
    /** Gère le catalogue et les commandes d'une boutique, sans la facturation. */
    SHOP_STAFF,
    /** Consulte les boutiques et les commandes ; aucune action financière. */
    SUPPORT,
    /** Offres, modération, suspension des boutiques. */
    ADMIN;

    public boolean isShopRole() {
        return this == SHOP_OWNER || this == SHOP_STAFF;
    }

    public boolean isPlatformRole() {
        return this == SUPPORT || this == ADMIN;
    }
}
