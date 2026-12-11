package ci.butiki.commerce;

import ci.butiki.commerce.shop.Shop;
import ci.butiki.commerce.shop.ShopCategory;
import ci.butiki.commerce.shop.ShopRepository;
import ci.butiki.commerce.shop.ShopTemplate;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import java.util.UUID;

/** Boutique enregistrée directement : le catalogue a besoin de son pays pour connaître la devise. */
final class TestShops {

    private TestShops() {}

    static void create(ShopRepository shops, UUID id, Country country) {
        String slug = "essai-" + UUID.randomUUID().toString().substring(0, 8);
        ShopContext.run(
                id,
                () -> shops.saveAndFlush(new Shop(
                        id, slug, "Chez Awa", ShopCategory.FOOD, ShopTemplate.GROCERY, country, UUID.randomUUID())));
    }
}
