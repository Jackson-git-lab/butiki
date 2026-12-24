package ci.butiki.gateway;

import java.util.Map;
import org.springframework.cloud.gateway.filter.ratelimit.RateLimiter;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import reactor.core.publisher.Mono;

/**
 * Limiteur de toutes les routes : les lectures de catalogue en cache ont leur compteur et leur plafond, plus haut ;
 * le reste suit les réglages de la route. La clé ({@link #catalogueKey}) dit dans quel cas on se trouve.
 */
class CatalogueAwareRateLimiter implements RateLimiter<RedisRateLimiter.Config> {

    private static final String CATALOGUE = "catalogue";

    private final RedisRateLimiter delegate;

    CatalogueAwareRateLimiter(RedisRateLimiter delegate, CatalogueLimitProperties limit) {
        this.delegate = delegate;
        delegate.getConfig()
                .put(
                        CATALOGUE,
                        new RedisRateLimiter.Config()
                                .setReplenishRate(limit.requestsPerSecond())
                                .setBurstCapacity(limit.burst()));
    }

    static String catalogueKey(String ip) {
        return CATALOGUE + ":" + ip;
    }

    @Override
    public Mono<Response> isAllowed(String routeId, String id) {
        return delegate.isAllowed(id.startsWith(CATALOGUE + ":") ? CATALOGUE : routeId, id);
    }

    @Override
    public Map<String, RedisRateLimiter.Config> getConfig() {
        return delegate.getConfig();
    }

    @Override
    public Class<RedisRateLimiter.Config> getConfigClass() {
        return delegate.getConfigClass();
    }

    @Override
    public RedisRateLimiter.Config newConfig() {
        return delegate.newConfig();
    }
}
