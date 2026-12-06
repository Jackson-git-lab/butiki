package ci.butiki.gateway;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.support.ipresolver.RemoteAddressResolver;
import org.springframework.cloud.gateway.support.ipresolver.XForwardedRemoteAddressResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

/** Adresse IP du client : clé de la limitation de débit, et transmise aux services ({@link ClientIpFilter}). */
@Configuration(proxyBeanMethods = false)
class RateLimitConfiguration {

    /**
     * Derrière un proxy, l'adresse de la connexion est celle du proxy : il faut lire X-Forwarded-For. Mais cet en-tête
     * peut être inventé par le client ; on ne retient donc que l'entrée ajoutée par nos propres proxys.
     */
    @Bean
    RemoteAddressResolver clientAddressResolver(GatewayProperties properties) {
        return properties.trustedProxies() > 0
                ? XForwardedRemoteAddressResolver.maxTrustedIndex(properties.trustedProxies())
                : new RemoteAddressResolver() {};
    }

    @Bean
    KeyResolver ipKeyResolver(RemoteAddressResolver clientAddressResolver) {
        return exchange -> Mono.justOrEmpty(ClientIpFilter.clientIp(clientAddressResolver, exchange));
    }
}
