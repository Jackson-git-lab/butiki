package ci.butiki.gateway;

import org.springframework.cloud.gateway.support.ipresolver.RemoteAddressResolver;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Les routes d'administration ne sont joignables que depuis {@code ADMIN_ALLOWED_IPS} (adresses et plages CIDR ; liste
 * vide : personne). Toute autre adresse reçoit 404, comme sur les hôtes publics du Caddy : rien ne révèle que la route
 * existe. Ce filtre passe avant la lecture du jeton, pour qu'un jeton invalide ne change pas la réponse.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class AdminAddressFilter implements WebFilter {

    private final RemoteAddressResolver resolver;
    private final IpRanges allowed;

    AdminAddressFilter(RemoteAddressResolver clientAddressResolver, AdminProperties properties) {
        this.resolver = clientAddressResolver;
        this.allowed = new IpRanges(properties.allowedIps());
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (!AdminPaths.matches(exchange) || isAllowed(exchange)) {
            return chain.filter(exchange);
        }
        exchange.getResponse().setStatusCode(HttpStatus.NOT_FOUND);
        return exchange.getResponse().setComplete();
    }

    private boolean isAllowed(ServerWebExchange exchange) {
        var address = resolver.resolve(exchange);
        return !allowed.isEmpty()
                && address != null
                && address.getAddress() != null
                && allowed.contains(address.getAddress());
    }
}
