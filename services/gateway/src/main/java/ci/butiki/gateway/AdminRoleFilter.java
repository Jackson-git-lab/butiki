package ci.butiki.gateway;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Rôle exigé sur les routes d'administration, après {@link AccessTokenFilter} (qui a vérifié le jeton et la session) :
 *
 * <ul>
 *   <li>pas de jeton : 401 {@code auth.required} ;
 *   <li>ni SUPPORT ni ADMIN, ou {@code mfa} absent de {@code amr} : 403 {@code auth.forbidden}.
 * </ul>
 *
 * <p>Le service revérifie le rôle et la validation en deux étapes : ce filtre n'est que la première barrière.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class AdminRoleFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (!AdminPaths.matches(exchange)) {
            return chain.filter(exchange);
        }
        Jwt jwt = exchange.getAttribute(AccessTokenFilter.JWT_ATTRIBUTE);
        if (jwt == null) {
            return reject(exchange, HttpStatus.UNAUTHORIZED, "auth.required", "Connexion requise");
        }
        List<String> roles = jwt.getClaimAsStringList("roles");
        List<String> amr = jwt.getClaimAsStringList("amr");
        boolean staff = roles != null && (roles.contains("SUPPORT") || roles.contains("ADMIN"));
        boolean mfa = amr != null && amr.contains("mfa");
        if (!staff || !mfa) {
            return reject(exchange, HttpStatus.FORBIDDEN, "auth.forbidden", "Accès refusé");
        }
        return chain.filter(exchange);
    }

    private static Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, String code, String title) {
        var response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (status == HttpStatus.UNAUTHORIZED) {
            response.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        String body = "{\"type\":\"about:blank\",\"title\":\"%s\",\"status\":%d,\"code\":\"%s\"}"
                .formatted(title, status.value(), code);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8))));
    }
}
