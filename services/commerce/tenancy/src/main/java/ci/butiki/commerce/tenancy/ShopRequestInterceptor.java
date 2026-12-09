package ci.butiki.commerce.tenancy;

import ci.butiki.security.ShopAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.server.PathContainer;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Routes {@code /shops/{shopId}/…} : vérifie que le jeton donne accès à cette boutique, puis en fait la boutique
 * courante le temps de la requête.
 *
 * <p>La vérification est faite ici, une fois pour toutes les routes : un contrôleur qui oublierait son
 * {@code @PreAuthorize} ne peut pas exposer une autre boutique. Un refus donne 403 {@code auth.forbidden}.
 */
public class ShopRequestInterceptor implements HandlerInterceptor {

    private static final PathPattern SHOP_ROUTE = PathPatternParser.defaultInstance.parse("/shops/{shopId}/**");

    private final ShopAccess shopAccess;

    public ShopRequestInterceptor(ShopAccess shopAccess) {
        this.shopAccess = shopAccess;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Optional<UUID> shopId = shopIdOf(request);
        if (shopId.isEmpty()) {
            return true;
        }
        if (!shopAccess.canManage(shopId.get())) {
            throw new AccessDeniedException("Pas d'accès à cette boutique");
        }
        ShopContext.set(shopId.get());
        return true;
    }

    @Override
    public void afterCompletion(
            HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        ShopContext.clear();
    }

    /** Identifiant de boutique de l'adresse ; vide pour les autres routes, comme {@code /shops/slug-available}. */
    static Optional<UUID> shopIdOf(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        PathPattern.PathMatchInfo match = SHOP_ROUTE.matchAndExtract(PathContainer.parsePath(path));
        if (match == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(match.getUriVariables().get("shopId")));
        } catch (IllegalArgumentException notAnId) {
            return Optional.empty();
        }
    }
}
