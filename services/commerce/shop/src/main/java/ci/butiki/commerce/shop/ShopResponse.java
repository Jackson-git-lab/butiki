package ci.butiki.commerce.shop;

import java.time.Instant;
import java.util.UUID;

record ShopResponse(
        UUID id,
        String slug,
        String name,
        ShopCategory category,
        ShopTemplate template,
        /** Code ISO du pays ; la devise et la langue de la vitrine en découlent. */
        String country,
        String currency,
        String locale,
        ShopTheme theme,
        ShopStatus status,
        /** Les informations légales obligatoires sont là : la boutique peut être publiée. */
        boolean legalComplete,
        Instant publishedAt,
        Instant createdAt) {

    static ShopResponse of(Shop shop) {
        return new ShopResponse(
                shop.getId(),
                shop.getSlug(),
                shop.getName(),
                shop.getCategory(),
                shop.getTemplate(),
                shop.getCountry().code(),
                shop.getCountry().currency().getCurrencyCode(),
                shop.getCountry().language().getLanguage(),
                shop.getTheme(),
                shop.getStatus(),
                shop.getLegal().map(l -> l.invalidFields().isEmpty()).orElse(false),
                shop.getPublishedAt().orElse(null),
                shop.getCreatedAt());
    }
}
