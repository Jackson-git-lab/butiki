package ci.butiki.gateway;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import reactor.core.publisher.Mono;

/**
 * Premier contrôle des jetons d'accès, avant tout service :
 *
 * <ul>
 *   <li>jeton mal signé, expiré ou destiné à un autre : 401 {@code auth.invalid-token}, le front le renouvelle ;
 *   <li>session fermée (déconnexion, vol détecté) : 401 {@code auth.revoked}, même si le jeton n'a pas expiré ;
 *   <li>pas de jeton : la requête passe, chaque service décide si le chemin est public.
 * </ul>
 *
 * <p>Les services revérifient la signature eux-mêmes (défense en profondeur) ; la liste des sessions fermées, dans
 * Valkey, n'est consultée qu'ici, une fois par requête.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AccessTokenFilter implements WebFilter {

    static final String COOKIE = "butiki_access";
    /** Jeton vérifié, laissé aux filtres suivants (contrôle des rôles) pour qu'ils ne le décodent pas une seconde fois. */
    static final String JWT_ATTRIBUTE = AccessTokenFilter.class.getName() + ".jwt";

    static final String REVOKED_PREFIX = "auth:revoked-session:";

    private static final Logger log = LoggerFactory.getLogger(AccessTokenFilter.class);
    private static final String BEARER = "Bearer ";

    private final ReactiveJwtDecoder decoder;
    private final ReactiveStringRedisTemplate redis;
    private final List<PathPattern> unchecked;

    AccessTokenFilter(AccessTokenProperties properties, ReactiveStringRedisTemplate redis) {
        var decoder =
                NimbusReactiveJwtDecoder.withJwkSetUri(properties.jwkSetUri()).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()),
                new JwtClaimValidator<List<String>>("aud", aud -> aud != null && aud.contains(properties.audience()))));
        this.decoder = decoder;
        this.redis = redis;
        this.unchecked = properties.uncheckedPaths().stream()
                .map(PathPatternParser.defaultInstance::parse)
                .toList();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String token = token(request);
        if (token == null
                || unchecked.stream().anyMatch(p -> p.matches(request.getPath().pathWithinApplication()))) {
            return chain.filter(exchange);
        }
        return decoder.decode(token)
                .flatMap(jwt -> isRevoked(jwt)
                        .flatMap(revoked -> revoked
                                ? reject(exchange, HttpStatus.UNAUTHORIZED, "auth.revoked", "Session fermée")
                                : verified(exchange, chain, jwt)))
                .onErrorResume(
                        BadJwtException.class,
                        e -> reject(
                                exchange, HttpStatus.UNAUTHORIZED, "auth.invalid-token", "Jeton invalide ou expiré"))
                .onErrorResume(org.springframework.security.oauth2.jwt.JwtException.class, e -> {
                    // Clés d'Identité injoignables : on ne sait pas juger le jeton, ce n'est pas la faute du client.
                    log.warn("Vérification du jeton impossible : {}", e.getMessage());
                    return reject(exchange, HttpStatus.SERVICE_UNAVAILABLE, "auth.unavailable", "Réessayez");
                });
    }

    private static Mono<Void> verified(ServerWebExchange exchange, WebFilterChain chain, Jwt jwt) {
        exchange.getAttributes().put(JWT_ATTRIBUTE, jwt);
        return chain.filter(exchange);
    }

    /**
     * Valkey indisponible : la requête passe. La liste ne couvre que les 15 min de vie d'un jeton déjà vérifié ;
     * bloquer toute l'API pour cela serait pire que le risque.
     */
    private Mono<Boolean> isRevoked(Jwt jwt) {
        String sid = jwt.getClaimAsString("sid");
        if (sid == null) {
            return Mono.just(false);
        }
        return redis.hasKey(REVOKED_PREFIX + sid).onErrorResume(e -> {
            log.warn("Liste des sessions fermées illisible, requête acceptée : {}", e.getMessage());
            return Mono.just(false);
        });
    }

    private static String token(ServerHttpRequest request) {
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization != null && authorization.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            return authorization.substring(BEARER.length()).strip();
        }
        HttpCookie cookie = request.getCookies().getFirst(COOKIE);
        return cookie == null || cookie.getValue().isBlank() ? null : cookie.getValue();
    }

    private static Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, String code, String title) {
        var response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (status == HttpStatus.UNAUTHORIZED) {
            response.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"");
        }
        String body = "{\"type\":\"about:blank\",\"title\":\"%s\",\"status\":%d,\"code\":\"%s\"}"
                .formatted(title, status.value(), code);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8))));
    }
}
