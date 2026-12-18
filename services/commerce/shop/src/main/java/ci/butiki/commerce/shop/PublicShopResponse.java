package ci.butiki.commerce.shop;

import java.util.UUID;

/**
 * Ce que la vitrine montre d'une boutique, sans connexion : ni propriétaire, ni informations internes.
 *
 * @param published {@code false} : la vitrine affiche « Ouvre bientôt », ou « Boutique en pause » si {@code paused}
 * @param paused boutique en pause pour impayé
 * @param sellerName nom du vendeur, pour les mentions légales en bas de page
 */
record PublicShopResponse(
        UUID id,
        String slug,
        String name,
        ShopTemplate template,
        String country,
        String currency,
        String locale,
        ShopTheme theme,
        ShopStatus status,
        boolean published,
        boolean paused,
        String sellerName) {

    static PublicShopResponse of(ShopResponse shop, String sellerName) {
        return new PublicShopResponse(
                shop.id(),
                shop.slug(),
                shop.name(),
                shop.template(),
                shop.country(),
                shop.currency(),
                shop.locale(),
                shop.theme(),
                shop.status(),
                shop.status() == ShopStatus.PUBLISHED && !shop.paused(),
                shop.paused(),
                sellerName);
    }
}
