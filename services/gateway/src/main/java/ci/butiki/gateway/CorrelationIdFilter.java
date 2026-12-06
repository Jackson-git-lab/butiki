package ci.butiki.gateway;

import io.micrometer.common.KeyValue;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.reactive.observation.ServerRequestObservationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Donne à chaque requête un identifiant de corrélation, transmis aux services et renvoyé au client.
 *
 * <p>Un identifiant reçu est gardé s'il est bien formé : un client ou Caddy peut ainsi suivre sa requête de bout en
 * bout. Sinon (absent, trop long, caractères inattendus), la passerelle en crée un, pour qu'aucune valeur arbitraire
 * n'arrive dans les journaux.
 *
 * <p>L'identifiant est aussi ajouté à la trace de la requête (attribut {@code correlation.id}) : à partir de celui que
 * le client communique, on retrouve la trace, puis tous les journaux des services traversés.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter implements WebFilter {

    public static final String HEADER = "X-Correlation-Id";

    static final String SPAN_ATTRIBUTE = "correlation.id";

    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9-]{8,64}");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String received = exchange.getRequest().getHeaders().getFirst(HEADER);
        String id = received != null && VALID.matcher(received).matches()
                ? received
                : UUID.randomUUID().toString();

        exchange.getResponse().getHeaders().set(HEADER, id);
        ServerRequestObservationContext.findCurrent(exchange.getAttributes())
                .ifPresent(observation -> observation.addHighCardinalityKeyValue(KeyValue.of(SPAN_ATTRIBUTE, id)));
        ServerWebExchange forwarded = exchange.mutate()
                .request(r -> r.headers(h -> h.set(HEADER, id)))
                .build();
        return chain.filter(forwarded);
    }
}
