package ci.butiki.security;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Droits de l'équipe Butiki, d'après le jeton, pour {@code @PreAuthorize} :
 *
 * <pre>
 * &#64;PreAuthorize("@platformAccess.admin()")
 * </pre>
 *
 * <p>Le rôle seul ne suffit pas : le jeton doit aussi dire, par {@code amr}, que la validation en deux étapes a été
 * saisie dans la session. Identité n'émet déjà pas ces rôles sans elle ; ce contrôle est la seconde barrière.
 */
public class PlatformAccess {

    public static final String AMR = "amr";
    public static final String MFA = "mfa";

    /** SUPPORT ou ADMIN, session complète. */
    public boolean staff() {
        return withMfa() && (has("ROLE_SUPPORT") || has("ROLE_ADMIN"));
    }

    /** ADMIN, session complète. */
    public boolean admin() {
        return withMfa() && has("ROLE_ADMIN");
    }

    private static boolean withMfa() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            return false;
        }
        List<String> amr = jwt.getClaimAsStringList(AMR);
        return amr != null && amr.contains(MFA);
    }

    private static boolean has(String authority) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Collection<? extends GrantedAuthority> authorities = auth == null ? null : auth.getAuthorities();
        return authorities != null && authorities.stream().anyMatch(a -> authority.equals(a.getAuthority()));
    }
}
