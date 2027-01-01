package ci.butiki.commerce.shop;

import java.time.LocalDate;
import java.util.UUID;

/**
 * @param expired la date de fin de diffusion est passée dans le pays de la boutique
 * @param version à renvoyer dans {@code If-Match} pour modifier la publicité
 */
public record AdResponse(
        UUID id,
        AdKind kind,
        UUID mediaId,
        String imageUrl,
        String title,
        String body,
        String cta,
        AdTone tone,
        String terms,
        AdTargetType targetType,
        UUID targetId,
        boolean active,
        LocalDate endsOn,
        boolean expired,
        long version) {

    static AdResponse of(ShopAd ad, LocalDate today) {
        return new AdResponse(
                ad.getId(),
                ad.getKind(),
                ad.getMediaId(),
                ad.getImageUrl(),
                ad.getTitle(),
                ad.getBody(),
                ad.getCta(),
                ad.getTone(),
                ad.getTerms(),
                ad.getTargetType(),
                ad.getTargetId(),
                ad.isActive(),
                ad.getEndsOn(),
                ad.isExpired(today),
                ad.getVersion());
    }
}
