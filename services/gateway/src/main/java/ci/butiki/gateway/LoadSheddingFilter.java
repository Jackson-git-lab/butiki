package ci.butiki.gateway;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Délestage : au-delà d'un nombre de requêtes en cours, la passerelle refuse tout de suite avec 503 et Retry-After.
 *
 * <p>Mieux vaut un refus rapide et explicite que des milliers de requêtes qui attendent, épuisent la mémoire et
 * finissent toutes en erreur. Les sondes de santé ne sont jamais refusées : l'orchestrateur ne doit pas croire la
 * passerelle morte parce qu'elle est chargée.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class LoadSheddingFilter implements WebFilter {

    private final AtomicInteger inFlight = new AtomicInteger();
    private final int max;
    private final String retryAfterSeconds;

    public LoadSheddingFilter(GatewayProperties properties) {
        this.max = properties.maxConcurrentRequests();
        this.retryAfterSeconds = String.valueOf(properties.retryAfter().toSeconds());
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (exchange.getRequest().getPath().value().startsWith("/actuator/")) {
            return chain.filter(exchange);
        }
        if (inFlight.incrementAndGet() > max) {
            inFlight.decrementAndGet();
            var response = exchange.getResponse();
            response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
            response.getHeaders().set(HttpHeaders.RETRY_AFTER, retryAfterSeconds);
            return response.setComplete();
        }
        return chain.filter(exchange).doFinally(signal -> inFlight.decrementAndGet());
    }

    int inFlight() {
        return inFlight.get();
    }
}
