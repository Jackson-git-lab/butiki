package ci.butiki.gateway;

import org.springframework.cloud.gateway.support.ipresolver.RemoteAddressResolver;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Transmet aux services l'adresse IP du client dans {@code X-Client-Ip}, pour leurs propres limites (envoi d'OTP par
 * adresse, par exemple).
 *
 * <p>L'en-tête est toujours écrasé : une valeur envoyée par le client n'atteint jamais un service.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class ClientIpFilter implements WebFilter {

    public static final String HEADER = "X-Client-Ip";

    private final RemoteAddressResolver resolver;

    ClientIpFilter(RemoteAddressResolver clientAddressResolver) {
        this.resolver = clientAddressResolver;
    }

    static String clientIp(RemoteAddressResolver resolver, ServerWebExchange exchange) {
        var address = resolver.resolve(exchange);
        return address == null || address.getAddress() == null
                ? null
                : address.getAddress().getHostAddress();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String ip = clientIp(resolver, exchange);
        ServerWebExchange forwarded = exchange.mutate()
                .request(r -> r.headers(h -> {
                    h.remove(HEADER);
                    if (ip != null) {
                        h.set(HEADER, ip);
                    }
                }))
                .build();
        return chain.filter(forwarded);
    }
}
