package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import ci.butiki.commerce.tenancy.ShopProfile;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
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
    private final JdbcTemplate jdbc;
    private final CustomDomains domains;
    private final IdentityVerifications verifications;

    PublicShops(
            ShopSlugRepository slugs,
            ShopReads reads,
            ShopRepository shops,
            JdbcTemplate jdbc,
            CustomDomains domains,
            IdentityVerifications verifications) {
        this.verifications = verifications;
        this.jdbc = jdbc;
        this.domains = domains;
        this.slugs = slugs;
        this.reads = reads;
        this.shops = shops;
    }

    Optional<PublicShopResponse> bySlug(String slug) {
        return idOf(slug)
                .flatMap(id -> ShopContext.run(
                        id,
                        () -> Optional.ofNullable(reads.get(id)).map(shop -> {
                            String seller = sellerName(id);
                            return PublicShopResponse.of(
                                    shop,
                                    seller,
                                    verifications.hasBadge(id, seller),
                                    domains.primaryHost(id).orElse(null));
                        })));
    }

    /** Vrai pour une boutique publiée, même en pause ou suspendue : sa page d'indisponibilité reste servie. */
    boolean isPublished(String slug) {
        return idOf(slug).map(this::isPublished).orElse(false);
    }

    boolean isPublished(UUID shopId) {
        ShopResponse shop = ShopContext.run(shopId, () -> reads.get(shopId));
        return shop != null && shop.status() == ShopStatus.PUBLISHED;
    }

    @Override
    public Optional<String> primaryHostOf(UUID shopId) {
        return domains.primaryHost(shopId);
    }

    @Override
    public Optional<UUID> publishedShopId(String slug) {
        return idOf(slug)
                .filter(id -> ShopContext.run(id, () -> {
                    ShopResponse shop = reads.get(id);
                    return shop != null
                            && shop.status() == ShopStatus.PUBLISHED
                            && !shop.paused()
                            && shop.moderationOrActive() == ModerationStatus.ACTIVE;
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

    @Override
    public Optional<ShopProfile> profileOf(UUID shopId) {
        return ShopContext.run(
                shopId,
                () -> shops.findById(shopId)
                        .map(shop -> new ShopProfile(
                                shop.getName(),
                                shop.getSlug(),
                                shop.getCountry(),
                                shop.getLegal().map(SellerLegalInfo::phone).orElse(null),
                                shop.getLegal().map(SellerLegalInfo::email).orElse(null))));
    }

    @Override
    public boolean isClosed(UUID shopId) {
        return ShopContext.run(shopId, () -> shops.findById(shopId))
                .map(shop -> shop.getStatus() == ShopStatus.CLOSED)
                .orElse(false);
    }

    @Override
    public boolean holdOpen(UUID shopId) {
        return jdbc.queryForList("select status from shop.shops where id = ? for share", String.class, shopId).stream()
                .noneMatch(ShopStatus.CLOSED.name()::equals);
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
