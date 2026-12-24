package ci.butiki.gateway;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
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
 *   <li>droits du compte changés depuis l'émission du jeton (employé retiré) : 401 {@code auth.stale-token}, le front
 *       le renouvelle et reçoit ses droits à jour ;
 *   <li>pas de jeton : la requête passe, chaque service décide si le chemin est public.
 * </ul>
 *
 * <p>Les services revérifient la signature eux-mêmes (défense en profondeur) ; la liste des sessions fermées et les
 * comptes aux jetons périmés, dans Valkey, ne sont consultés qu'ici, en une lecture par requête.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AccessTokenFilter implements WebFilter {

    static final String COOKIE = "butiki_access";
    /** Jeton vérifié, laissé aux filtres suivants (contrôle des rôles) pour qu'ils ne le décodent pas une seconde fois. */
    static final String JWT_ATTRIBUTE = AccessTokenFilter.class.getName() + ".jwt";

    static final String REVOKED_PREFIX = "auth:revoked-session:";
    /** Valeur : instant du changement de droits, en secondes ; les jetons émis jusque-là sont périmés. */
    static final String STALE_PREFIX = "auth:tokens-stale:";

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
                .flatMap(jwt -> check(jwt).flatMap(verdict -> switch (verdict) {
                    case REVOKED -> reject(exchange, HttpStatus.UNAUTHORIZED, "auth.revoked", "Session fermée");
                    case STALE -> reject(exchange, HttpStatus.UNAUTHORIZED, "auth.stale-token", "Droits à actualiser");
                    case VALID -> verified(exchange, chain, jwt);
                }))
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

    private enum Verdict {
        VALID,
        REVOKED,
        STALE
    }

    /**
     * Valkey indisponible : la requête passe. Ces clés ne couvrent que la vie d'un jeton déjà vérifié (15 min, 5 pour
     * un employé) ; bloquer toute l'API pour cela serait pire que le risque.
     */
    private Mono<Verdict> check(Jwt jwt) {
        String sid = jwt.getClaimAsString("sid");
        List<String> keys = List.of(REVOKED_PREFIX + sid, STALE_PREFIX + jwt.getSubject());
        return redis.opsForValue()
                .multiGet(keys)
                .map(values -> {
                    if (sid != null && values.get(0) != null) {
                        return Verdict.REVOKED;
                    }
                    return isStale(jwt, values.get(1)) ? Verdict.STALE : Verdict.VALID;
                })
                .onErrorResume(e -> {
                    log.warn("Liste des sessions fermées illisible, requête acceptée : {}", e.getMessage());
                    return Mono.just(Verdict.VALID);
                });
    }

    private static boolean isStale(Jwt jwt, String since) {
        Instant issuedAt = jwt.getIssuedAt();
        return since != null && (issuedAt == null || issuedAt.getEpochSecond() <= Long.parseLong(since));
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
