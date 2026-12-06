package ci.butiki.gateway;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages propres à la passerelle.
 *
 * @param trustedProxies nombre de proxys de confiance devant la passerelle (0 : X-Forwarded-For ignoré)
 * @param maxConcurrentRequests requêtes en cours au-delà desquelles la passerelle répond 503
 * @param retryAfter délai conseillé au client dans l'en-tête Retry-After
 */
@ConfigurationProperties("butiki.gateway")
public record GatewayProperties(int trustedProxies, int maxConcurrentRequests, Duration retryAfter) {}
