package ci.butiki.commerce.shop;

import java.util.UUID;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

/** Configuration d'une boutique, avec cache-aside (10 minutes), retirée du cache dès qu'elle change. */
@Service
class ShopReads {

    static final String CACHE = "shop.config";

    private final ShopRepository shops;

    ShopReads(ShopRepository shops) {
        this.shops = shops;
    }

    /** {@code null} si la boutique n'existe pas : une absence n'est pas mise en cache. */
    @Cacheable(cacheNames = CACHE, key = "#shopId.toString()", unless = "#result == null")
    public ShopResponse get(UUID shopId) {
        return shops.findById(shopId).map(ShopResponse::of).orElse(null);
    }

    /** Après le commit, pour qu'une lecture concurrente ne remette pas l'ancienne version en cache. */
    @Component
    static class Eviction {

        private final CacheManager caches;

        Eviction(CacheManager caches) {
            this.caches = caches;
        }

        @TransactionalEventListener(fallbackExecution = true)
        void on(ShopChanged event) {
            Cache cache = caches.getCache(CACHE);
            if (cache != null) {
                cache.evict(event.shopId().toString());
            }
        }
    }
}
