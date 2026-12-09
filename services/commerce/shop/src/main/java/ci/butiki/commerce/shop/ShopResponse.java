package ci.butiki.commerce.shop;

import java.time.Instant;
import java.util.UUID;

record ShopResponse(
        UUID id,
        String slug,
        String name,
        ShopCategory category,
        ShopTemplate template,
        ShopTheme theme,
        ShopStatus status,
        Instant createdAt) {

    static ShopResponse of(Shop shop) {
        return new ShopResponse(
                shop.getId(),
                shop.getSlug(),
                shop.getName(),
                shop.getCategory(),
                shop.getTemplate(),
                shop.getTheme(),
                shop.getStatus(),
                shop.getCreatedAt());
    }
}
