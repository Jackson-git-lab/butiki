package ci.butiki.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Trouve le jeton d'accès : en-tête {@code Authorization: Bearer} (appels entre services, outils), sinon cookie
 * {@code butiki_access} (navigateur).
 *
 * <p>Sur un chemin public, le jeton est ignoré : un vieux cookie expiré ne doit pas empêcher de se connecter. Sur un
 * chemin à authentification facultative, il est lu s'il est présent.
 */
public class AccessTokenResolver implements BearerTokenResolver {

    public static final String COOKIE = "butiki_access";

    private final BearerTokenResolver header = new DefaultBearerTokenResolver();
    private final RequestMatcher publicPaths;
    private final RequestMatcher optionalAuthPaths;

    public AccessTokenResolver(RequestMatcher publicPaths) {
        this(publicPaths, request -> false);
    }

    public AccessTokenResolver(RequestMatcher publicPaths, RequestMatcher optionalAuthPaths) {
        this.publicPaths = publicPaths;
        this.optionalAuthPaths = optionalAuthPaths;
    }

    @Override
    public String resolve(HttpServletRequest request) {
        if (publicPaths.matches(request) && !optionalAuthPaths.matches(request)) {
            return null;
        }
        if (request.getHeader(HttpHeaders.AUTHORIZATION) != null) {
            return header.resolve(request);
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(c -> COOKIE.equals(c.getName()) && !c.getValue().isBlank())
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }
}
