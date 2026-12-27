package ci.butiki.identity.account;

import ci.butiki.security.StaffPermission;
import java.util.List;

/** Profil d'un employé, traduit en permissions dans son jeton : les services ne connaissent que les permissions. */
public enum StaffProfile {
    /** Vendeur. */
    SELLER(StaffPermission.ORDERS, StaffPermission.CATALOG),
    /** Préparateur de commandes. */
    ORDER_PREPARER(StaffPermission.ORDERS),
    /** Gérant. */
    MANAGER(
            StaffPermission.ORDERS,
            StaffPermission.CATALOG,
            StaffPermission.CUSTOMERS,
            StaffPermission.DELIVERY,
            StaffPermission.PROMOTIONS,
            StaffPermission.STATS);

    private final List<StaffPermission> permissions;

    StaffProfile(StaffPermission... permissions) {
        this.permissions = List.of(permissions);
    }

    public List<StaffPermission> permissions() {
        return permissions;
    }
}
