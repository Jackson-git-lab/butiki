package ci.butiki.gateway;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.support.ipresolver.RemoteAddressResolver;
import org.springframework.cloud.gateway.support.ipresolver.XForwardedRemoteAddressResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

/** Clé de la limitation de débit : l'adresse IP du client. */
@Configuration(proxyBeanMethods = false)
class RateLimitConfiguration {

    /**
     * Derrière un proxy, l'adresse de la connexion est celle du proxy : il faut lire X-Forwarded-For. Mais cet en-tête
     * peut être inventé par le client ; on ne retient donc que l'entrée ajoutée par nos propres proxys.
     */
    @Bean
    KeyResolver ipKeyResolver(GatewayProperties properties) {
        RemoteAddressResolver resolver = properties.trustedProxies() > 0
                ? XForwardedRemoteAddressResolver.maxTrustedIndex(properties.trustedProxies())
                : new RemoteAddressResolver() {};
        return exchange -> {
            var address = resolver.resolve(exchange);
            return Mono.justOrEmpty(
                    address == null ? null : address.getAddress().getHostAddress());
        };
    }
}
