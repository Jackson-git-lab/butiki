package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Lecture publique des boutiques, pour la vitrine. L'annuaire des adresses n'a pas de Row-Level Security ; la
 * boutique elle-même est lue dans son propre contexte, donc toujours isolée.
 */
@Service
class PublicShops implements ShopDirectory {

    private final ShopSlugRepository slugs;
    private final ShopReads reads;
    private final ShopRepository shops;

    PublicShops(ShopSlugRepository slugs, ShopReads reads, ShopRepository shops) {
        this.slugs = slugs;
        this.reads = reads;
        this.shops = shops;
    }

    Optional<PublicShopResponse> bySlug(String slug) {
        return idOf(slug)
                .flatMap(id -> ShopContext.run(
                        id,
                        () -> Optional.ofNullable(reads.get(id))
                                .map(shop -> PublicShopResponse.of(shop, sellerName(id)))));
    }

    @Override
    public Optional<UUID> publishedShopId(String slug) {
        return idOf(slug)
                .filter(id -> ShopContext.run(id, () -> {
                    ShopResponse shop = reads.get(id);
                    return shop != null && shop.status() == ShopStatus.PUBLISHED;
                }));
    }

    @Override
    public Optional<String> slugOf(UUID shopId) {
        return Optional.ofNullable(ShopContext.run(shopId, () -> reads.get(shopId)))
                .map(ShopResponse::slug);
    }

    @Override
    public Optional<String> nameOf(UUID shopId) {
        return Optional.ofNullable(ShopContext.run(shopId, () -> reads.get(shopId)))
                .map(ShopResponse::name);
    }

    private Optional<UUID> idOf(String slug) {
        if (slug == null || slug.length() > 63) {
            return Optional.empty();
        }
        return slugs.findById(slug.toLowerCase(Locale.ROOT)).map(ShopSlug::getShopId);
    }

    private String sellerName(UUID shopId) {
        return shops.findById(shopId)
                .flatMap(Shop::getLegal)
                .map(SellerLegalInfo::sellerName)
                .orElse(null);
    }
}
