package ci.butiki.commerce.shop;

import java.util.UUID;

/**
 * Ce que la vitrine montre d'une boutique, sans connexion : ni propriétaire, ni informations internes.
 *
 * @param published {@code false} : la vitrine affiche « Ouvre bientôt », ou « Boutique en pause » si {@code paused}
 * @param paused boutique en pause pour impayé
 * @param sellerName nom du vendeur, pour les mentions légales en bas de page
 * @param identityVerified Jèko a vérifié l'identité du vendeur affiché : la vitrine montre le badge
 * @param primaryHost domaine personnalisé principal, adresse canonique de la boutique ; absent sans domaine servi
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
        String sellerName,
        boolean identityVerified,
        String primaryHost) {

    /**
     * Une boutique suspendue ou bannie par la plateforme se présente comme suspendue : la vitrine affiche « boutique
     * indisponible » sans dire pourquoi, et rien n'est indexé ni commandable.
     */
    static PublicShopResponse of(ShopResponse shop, String sellerName, boolean verified, String primaryHost) {
        boolean moderated = shop.moderationOrActive() != ModerationStatus.ACTIVE;
        return new PublicShopResponse(
                shop.id(),
                shop.slug(),
                shop.name(),
                shop.template(),
                shop.country(),
                shop.currency(),
                shop.locale(),
                shop.theme(),
                moderated ? ShopStatus.SUSPENDED : shop.status(),
                shop.status() == ShopStatus.PUBLISHED && !shop.paused() && !moderated,
                shop.paused(),
                sellerName,
                verified && !moderated && shop.status() != ShopStatus.CLOSED,
                primaryHost);
    }
}
