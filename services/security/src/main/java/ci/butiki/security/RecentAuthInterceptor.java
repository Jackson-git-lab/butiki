package ci.butiki.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Applique {@link RecentAuth} avant l'appel du contrôleur : un jeton sans {@code auth_time}, ou trop ancien, est refusé
 * en 403 {@code auth.reauthentication-required}.
 */
class RecentAuthInterceptor implements HandlerInterceptor {

    static final String CODE = "auth.reauthentication-required";

    private final Clock clock;
    private final ProblemResponses problems = new ProblemResponses();

    RecentAuthInterceptor(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        RecentAuth rule = AnnotatedElementUtils.findMergedAnnotation(method.getMethod(), RecentAuth.class);
        if (rule == null) {
            rule = AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), RecentAuth.class);
        }
        if (rule == null || isRecent(Duration.ofSeconds(rule.maxAgeSeconds()))) {
            return true;
        }
        problems.write(response, HttpStatus.FORBIDDEN, CODE, "Reconnectez-vous pour continuer");
        return false;
    }

    private boolean isRecent(Duration maxAge) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            return false;
        }
        Instant authTime = jwt.getClaimAsInstant("auth_time");
        return authTime != null && !authTime.isBefore(clock.instant().minus(maxAge));
    }
}
