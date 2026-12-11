package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCountries;
import ci.butiki.commerce.tenancy.UnknownShopException;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

/**
 * Pays d'une boutique, lu dans son propre contexte (donc sous Row-Level Security) et gardé en cache. Il ne change
 * jamais : rien à invalider.
 */
@Service
class ShopCountryReads implements ShopCountries {

    static final String CACHE = "shop.country";

    private final ShopRepository shops;

    ShopCountryReads(ShopRepository shops) {
        this.shops = shops;
    }

    /** Une boutique inconnue lève une erreur : rien n'est alors mis en cache. */
    @Override
    @Cacheable(cacheNames = CACHE, key = "#shopId.toString()")
    public Country of(UUID shopId) {
        return ShopContext.run(shopId, () -> shops.findById(shopId))
                .map(Shop::getCountry)
                .orElseThrow(() -> new UnknownShopException(shopId));
    }
}
