package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopContext;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** La fiche d'une boutique pour l'export des données de son propriétaire. */
@Service
public class OwnedShops {

    /** @param legal identité du vendeur saisie par le propriétaire, si elle l'a été */
    @Schema(name = "ExportedShopProfile")
    public record Profile(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String slug,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String category,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String country,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String moderationStatus,

            Instant publishedAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt,

            SellerLegalInfo legal,

            @Schema(description = "Identité du vendeur vérifiée par Jèko ; aucune pièce n'est gardée")
            Instant identityVerifiedAt) {}

    /**
     * Où en est une boutique pour la suppression du compte de son propriétaire.
     *
     * @param closed fermée par son propriétaire
     * @param purged identités effacées après le délai de fermeture
     * @param banned bannie par l'équipe
     */
    public record ClosureState(boolean closed, boolean purged, boolean banned) {}

    private final ShopRepository shops;
    private final TransactionTemplate readOnly;

    private final IdentityVerifications verifications;

    OwnedShops(
            ShopRepository shops, PlatformTransactionManager transactionManager, IdentityVerifications verifications) {
        this.verifications = verifications;
        this.shops = shops;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
    }

    /** Vide si la boutique n'existe pas ou appartient à un autre compte. */
    public Optional<Profile> of(UUID shopId, UUID ownerAccountId) {
        return ShopContext.run(
                shopId,
                () -> readOnly.execute(tx -> shops.findById(shopId)
                        .filter(shop -> shop.getOwnerAccountId().equals(ownerAccountId))
                        .map(shop -> new Profile(
                                shop.getId(),
                                shop.getSlug(),
                                shop.getName(),
                                shop.getCategory().name(),
                                shop.getCountry().code(),
                                shop.getStatus().name(),
                                shop.getModerationStatus().name(),
                                shop.getPublishedAt().orElse(null),
                                shop.getCreatedAt(),
                                shop.getLegal().orElse(null),
                                verifications.view(shopId).verifiedAt()))));
    }

    /** Vide si la boutique n'existe pas ou appartient à un autre compte. */
    public Optional<ClosureState> closureOf(UUID shopId, UUID ownerAccountId) {
        return ShopContext.run(
                shopId,
                () -> readOnly.execute(tx -> shops.findById(shopId)
                        .filter(shop -> shop.getOwnerAccountId().equals(ownerAccountId))
                        .map(shop -> new ClosureState(
                                shop.getStatus() == ShopStatus.CLOSED,
                                shop.getPurgedAt().isPresent(),
                                shop.getModerationStatus() == ModerationStatus.BANNED))));
    }
}
