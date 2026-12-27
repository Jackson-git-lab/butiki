package ci.butiki.commerce.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.security.ShopAccess;
import ci.butiki.security.StaffAccess;
import ci.butiki.security.StaffPermission;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.method.HandlerMethod;

class ShopRequestInterceptorTest {

    private final UUID shopA = Ids.next();
    private final UUID shopB = Ids.next();
    private Optional<PlanLimits.Limits> paid = Optional.empty();
    private final ShopRequestInterceptor interceptor =
            new ShopRequestInterceptor(new ShopAccess(), () -> shopId -> paid);
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void reset() {
        ShopContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void makesTheShopOfTheRouteCurrentForTheRequest() {
        signedInAsOwnerOf(shopA);
        var request = get("/shops/" + shopA + "/products");

        assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
        assertThat(ShopContext.require()).isEqualTo(shopA);

        interceptor.afterCompletion(request, response, new Object(), null);
        assertThat(ShopContext.current()).isEmpty();
    }

    @Test
    void refusesAnotherShopThanTheOneOfTheToken() {
        signedInAsOwnerOf(shopA);

        assertThatThrownBy(() -> interceptor.preHandle(get("/shops/" + shopB), response, new Object()))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(ShopContext.current()).isEmpty();
    }

    @Test
    void refusesACustomerOfTheShop() {
        signedIn(shopA, "ROLE_CUSTOMER");

        assertThatThrownBy(() -> interceptor.preHandle(get("/shops/" + shopA), response, new Object()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void anEmployeePassesOnlyOnAnOpenRouteWithThePermissionAndTheTeamPlan() throws Exception {
        var request = get("/shops/" + shopA + "/orders");
        var orders = handler("orders");
        signedInAsStaff(shopA, "ORDERS");

        assertThatThrownBy(() -> interceptor.preHandle(request, response, orders))
                .isInstanceOf(TeamNotInPlanException.class);
        assertThat(ShopContext.current()).isEmpty();

        paid = Optional.of(new PlanLimits.Limits("PRO", 10, 3, false, Set.of(PlanLimits.TEAM)));
        assertThat(interceptor.preHandle(request, response, orders)).isTrue();
        assertThat(interceptor.preHandle(request, response, handler("anyStaff")))
                .isTrue();

        for (Object closed : List.of(handler("ownerOnly"), handler("catalog"), new Object())) {
            assertThatThrownBy(() -> interceptor.preHandle(request, response, closed))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void anEmployeeWithoutPermissionsHasNoAccess() throws Exception {
        paid = Optional.of(new PlanLimits.Limits("PRO", 10, 3, false, Set.of(PlanLimits.TEAM)));
        signedIn(shopA, "ROLE_SHOP_STAFF");
        var request = get("/shops/" + shopA);
        var anyStaff = handler("anyStaff");

        assertThatThrownBy(() -> interceptor.preHandle(request, response, anyStaff))
                .isInstanceOf(AccessDeniedException.class);
    }

    private HandlerMethod handler(String name) throws NoSuchMethodException {
        return new HandlerMethod(new Routes(), Routes.class.getDeclaredMethod(name));
    }

    static class Routes {
        @StaffAccess(StaffPermission.ORDERS)
        void orders() {}

        @StaffAccess(StaffPermission.CATALOG)
        void catalog() {}

        @StaffAccess
        void anyStaff() {}

        void ownerOnly() {}
    }

    @Test
    void ignoresRoutesThatAreNotAboutOneShop() {
        assertThat(interceptor.preHandle(get("/shops/slug-available"), response, new Object()))
                .isTrue();
        assertThat(interceptor.preHandle(get("/shops"), response, new Object())).isTrue();
        assertThat(ShopContext.current()).isEmpty();
    }

    @Test
    void readsTheShopIdAfterTheContextPath() {
        var request = get("/api/shops/" + shopA + "/orders/42");
        request.setContextPath("/api");

        assertThat(ShopRequestInterceptor.shopIdOf(request)).contains(shopA);
    }

    private static MockHttpServletRequest get(String uri) {
        var request = new MockHttpServletRequest("GET", uri);
        request.setRequestURI(uri);
        return request;
    }

    private static void signedInAsOwnerOf(UUID shopId) {
        signedIn(shopId, "ROLE_SHOP_OWNER");
    }

    private static void signedInAsStaff(UUID shopId, String... permissions) {
        signedIn(shopId, "ROLE_SHOP_STAFF", List.of(permissions));
    }

    private static void signedIn(UUID shopId, String role) {
        signedIn(shopId, role, null);
    }

    private static void signedIn(UUID shopId, String role, List<String> permissions) {
        Jwt jwt = Jwt.withTokenValue("jeton")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim(ShopAccess.SHOP_ID, shopId.toString())
                .claims(c -> {
                    if (permissions != null) {
                        c.put(ShopAccess.SHOP_PERMISSIONS, permissions);
                    }
                })
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(role))));
    }
}
