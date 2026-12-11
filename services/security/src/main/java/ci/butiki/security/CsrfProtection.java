package ci.butiki.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Double envoi du jeton CSRF : Identité dépose un cookie {@code XSRF-TOKEN} lisible par le front, qui recopie sa
 * valeur dans l'en-tête {@code X-XSRF-TOKEN} de chaque requête qui modifie quelque chose. Un autre site peut faire
 * envoyer nos cookies par le navigateur, mais il ne peut pas les lire : il ne peut donc pas remplir l'en-tête.
 *
 * <p>Rien n'est gardé côté serveur : le cookie et l'en-tête doivent seulement être égaux. Tous les services
 * acceptent donc le même jeton.
 *
 * <p>Le filtre est posé à la main plutôt qu'avec {@code http.csrf()} : le serveur de ressources de Spring dispense de
 * CSRF toute requête où il trouve un jeton d'accès, et notre jeton arrive aussi par cookie, justement le cas à
 * protéger. Le jeton n'est jamais écrit dans une page, seulement dans le cookie : pas besoin de le masquer (BREACH).
 */
final class CsrfProtection {

    static final String COOKIE = "XSRF-TOKEN";
    static final String HEADER = "X-XSRF-TOKEN";

    private CsrfProtection() {}

    static CsrfFilter filter(
            ResourceServerProperties.Csrf settings, RequestMatcher optionalAuthPaths, AccessDeniedHandler denied) {
        var filter = new CsrfFilter(repository(settings));
        filter.setRequireCsrfProtectionMatcher(requiresProtection(settings, optionalAuthPaths));
        filter.setRequestHandler(new CsrfTokenRequestAttributeHandler());
        filter.setAccessDeniedHandler(denied);
        return filter;
    }

    static CookieCsrfTokenRepository repository(ResourceServerProperties.Csrf settings) {
        var repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> {
            cookie.path("/").secure(settings.secure()).sameSite("Lax");
            if (settings.domain() != null && !settings.domain().isBlank()) {
                cookie.domain(settings.domain());
            }
        });
        return repository;
    }

    /**
     * Méthodes qui modifient (POST, PUT, PATCH, DELETE), sauf :
     *
     * <ul>
     *   <li>requêtes avec {@code Authorization: Bearer} : un navigateur n'ajoute jamais cet en-tête de lui-même, seul
     *       un programme qui détient le jeton peut le faire (appels entre services, outils) ;
     *   <li>chemins déclarés dans {@code butiki.security.csrf.ignored-paths} (webhooks, signés par le prestataire) ;
     *   <li>chemins à authentification facultative, tant que le navigateur n'envoie pas le cookie d'accès : un
     *       invité n'a aucune session qu'un autre site pourrait emprunter, donc pas de cookie CSRF non plus.
     * </ul>
     */
    static RequestMatcher requiresProtection(ResourceServerProperties.Csrf settings, RequestMatcher optionalAuthPaths) {
        List<RequestMatcher> ignored = new ArrayList<>();
        for (String path : settings.ignoredPaths()) {
            ignored.add(PathPatternRequestMatcher.pathPattern(path));
        }
        return request -> CsrfFilter.DEFAULT_CSRF_MATCHER.matches(request)
                && !hasBearerHeader(request)
                && !(optionalAuthPaths.matches(request) && !hasAccessCookie(request))
                && ignored.stream().noneMatch(m -> m.matches(request));
    }

    private static boolean hasAccessCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        return cookies != null
                && Arrays.stream(cookies)
                        .anyMatch(c -> AccessTokenResolver.COOKIE.equals(c.getName())
                                && !c.getValue().isBlank());
    }

    private static boolean hasBearerHeader(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        return authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7);
    }
}
