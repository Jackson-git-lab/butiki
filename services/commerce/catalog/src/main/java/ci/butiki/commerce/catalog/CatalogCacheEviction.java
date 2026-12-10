package ci.butiki.commerce.catalog;

import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Retire du cache un produit modifié, après le commit : avant, une lecture concurrente pourrait remettre en cache
 * l'ancienne version. Le TTL de 10 minutes rattrape un message perdu (Valkey indisponible au mauvais moment).
 */
@Component
class CatalogCacheEviction {

    private final CacheManager caches;

    CatalogCacheEviction(CacheManager caches) {
        this.caches = caches;
    }

    @TransactionalEventListener(fallbackExecution = true)
    void on(ProductChanged event) {
        Cache cache = caches.getCache(ProductReads.CACHE);
        if (cache != null) {
            cache.evict(ProductReads.key(event.shopId(), event.productId()));
        }
    }
}
