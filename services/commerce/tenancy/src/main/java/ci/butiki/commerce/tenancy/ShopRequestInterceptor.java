package ci.butiki.commerce.tenancy;

import ci.butiki.security.ShopAccess;
import ci.butiki.security.StaffAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.http.server.PathContainer;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Routes {@code /shops/{shopId}/…} : vérifie que le jeton donne accès à cette boutique, puis en fait la boutique
 * courante le temps de la requête.
 *
 * <p>La vérification est faite ici, une fois pour toutes les routes : un contrôleur qui oublierait son
 * {@code @PreAuthorize} ne peut pas exposer une autre boutique. Un refus donne 403 {@code auth.forbidden}.
 *
 * <p>Refus par défaut pour un employé : il ne passe que sur une route marquée {@link StaffAccess}, avec la
 * permission voulue, et tant que l'offre de la boutique comprend une équipe (sinon 403 {@code team.not-in-plan}).
 * Le propriétaire passe toujours.
 */
public class ShopRequestInterceptor implements HandlerInterceptor {

    private static final PathPattern SHOP_ROUTE = PathPatternParser.defaultInstance.parse("/shops/{shopId}/**");

    private final ShopAccess shopAccess;

    private final Supplier<PlanLimits> plans;

    public ShopRequestInterceptor(ShopAccess shopAccess, Supplier<PlanLimits> plans) {
        this.shopAccess = shopAccess;
        this.plans = plans;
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
        if (!shopAccess.owns(shopId.get())) {
            try {
                checkStaff(shopId.get(), handler);
            } catch (RuntimeException refused) {
                // Un refus ici ne passe pas par afterCompletion.
                ShopContext.clear();
                throw refused;
            }
        }
        return true;
    }

    private void checkStaff(UUID shopId, Object handler) {
        StaffAccess access = staffAccessOf(handler);
        if (access == null || !shopAccess.staffMay(shopId, access.value())) {
            throw new AccessDeniedException("Route fermée aux employés");
        }
        if (!plans.get().includes(shopId, PlanLimits.TEAM)) {
            throw new TeamNotInPlanException();
        }
    }

    /** L'annotation de la méthode, sinon celle du contrôleur ; rien pour ce qui n'est pas un contrôleur. */
    private static StaffAccess staffAccessOf(Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return null;
        }
        StaffAccess access = method.getMethodAnnotation(StaffAccess.class);
        return access != null ? access : method.getBeanType().getAnnotation(StaffAccess.class);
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
