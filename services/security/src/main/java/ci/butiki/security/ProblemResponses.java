package ci.butiki.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Refus au format RFC 9457, avec un {@code code} stable comme les autres erreurs de l'API :
 *
 * <ul>
 *   <li>401 {@code auth.required} : pas de jeton ;
 *   <li>401 {@code auth.invalid-token} : jeton expiré, mal signé ou destiné à un autre : le front le renouvelle ;
 *   <li>403 {@code auth.forbidden} : jeton valable, mais rôle ou boutique insuffisants ;
 *   <li>403 {@code auth.csrf} : jeton CSRF absent ou différent du cookie : le front en redemande un et réessaie.
 * </ul>
 */
public class ProblemResponses implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final JsonMapper json = JsonMapper.builder().build();

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException e)
            throws IOException {
        boolean invalid = e instanceof InvalidBearerTokenException;
        // RFC 6750 : le client apprend qu'il faut un jeton Bearer, et pourquoi le sien est refusé.
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, invalid ? "Bearer error=\"invalid_token\"" : "Bearer");
        write(
                response,
                HttpStatus.UNAUTHORIZED,
                invalid ? "auth.invalid-token" : "auth.required",
                invalid ? "Jeton invalide ou expiré" : "Connexion requise");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException e)
            throws IOException {
        if (e instanceof CsrfException) {
            write(response, HttpStatus.FORBIDDEN, "auth.csrf", "Jeton CSRF absent ou invalide");
            return;
        }
        write(response, HttpStatus.FORBIDDEN, "auth.forbidden", "Accès refusé");
    }

    private void write(HttpServletResponse response, HttpStatus status, String code, String title) throws IOException {
        // Même forme que les ProblemDetail de Spring MVC, champs à plat (RFC 9457).
        var problem = new LinkedHashMap<String, Object>();
        problem.put("type", "about:blank");
        problem.put("title", title);
        problem.put("status", status.value());
        problem.put("code", code);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }
}
