package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

class CatalogCacheEvictionTest {

    @Test
    void aChangedProductLeavesTheCacheOthersStay() {
        var caches = new ConcurrentMapCacheManager(ProductReads.CACHE);
        var cache = caches.getCache(ProductReads.CACHE);
        UUID shopId = UUID.randomUUID();
        UUID changed = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        cache.put(ProductReads.key(shopId, changed), "ancienne version");
        cache.put(ProductReads.key(shopId, other), "inchangé");

        new CatalogCacheEviction(caches).on(new ProductChanged(shopId, changed));

        assertThat(cache.get(ProductReads.key(shopId, changed))).isNull();
        assertThat(cache.get(ProductReads.key(shopId, other))).isNotNull();
    }
}
