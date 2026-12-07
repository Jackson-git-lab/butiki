package ci.butiki.security;

import java.util.Collection;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Appartenance à une boutique, d'après le jeton, pour {@code @PreAuthorize} :
 *
 * <pre>
 * &#64;PreAuthorize("@shopAccess.canManage(#shopId)")
 * </pre>
 *
 * <p>Le rôle de boutique du jeton ne vaut que pour la boutique de son {@code shop_id} : être propriétaire d'une
 * boutique ne donne aucun droit sur une autre.
 */
public class ShopAccess {

    public static final String SHOP_ID = "shop_id";

    /** Propriétaire ou employé de cette boutique. */
    public boolean canManage(UUID shopId) {
        return isShopOf(shopId) && (has("ROLE_SHOP_OWNER") || has("ROLE_SHOP_STAFF"));
    }

    /** Propriétaire de cette boutique : facturation, équipe. */
    public boolean owns(UUID shopId) {
        return isShopOf(shopId) && has("ROLE_SHOP_OWNER");
    }

    private static boolean isShopOf(UUID shopId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return shopId != null
                && auth != null
                && auth.getPrincipal() instanceof Jwt jwt
                && shopId.toString().equals(jwt.getClaimAsString(SHOP_ID));
    }

    private static boolean has(String authority) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Collection<? extends GrantedAuthority> authorities = auth == null ? null : auth.getAuthorities();
        return authorities != null && authorities.stream().anyMatch(a -> authority.equals(a.getAuthority()));
    }
}
