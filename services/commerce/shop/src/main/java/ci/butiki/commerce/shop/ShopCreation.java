package ci.butiki.commerce.shop;

import ci.butiki.commerce.shop.ShopRejectedException.Reason;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCreated;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Création d'une boutique : la boutique, son adresse dans l'annuaire, puis le rôle de propriétaire chez Identité,
 * dans une seule transaction. Si Identité refuse ou ne répond pas, rien n'est enregistré.
 */
@Service
class ShopCreation {

    private static final Pattern COLOR = Pattern.compile("^#[0-9a-fA-F]{6}$");

    private final ShopRepository shops;
    private final ShopSlugRepository slugs;
    private final ShopOwners owners;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;

    ShopCreation(
            ShopRepository shops,
            ShopSlugRepository slugs,
            ShopOwners owners,
            ApplicationEventPublisher events,
            PlatformTransactionManager transactionManager) {
        this.shops = shops;
        this.slugs = slugs;
        this.owners = owners;
        this.events = events;
        this.tx = new TransactionTemplate(transactionManager);
    }

    SlugAvailability availability(String slug) {
        var problem = Slugs.check(slug);
        if (problem.isPresent()) {
            var reason = switch (problem.get()) {
                case INVALID -> SlugAvailability.Reason.INVALID;
                case RESERVED -> SlugAvailability.Reason.RESERVED;
            };
            return new SlugAvailability(slug, false, reason);
        }
        // L'annuaire n'a pas de Row-Level Security : il voit les adresses de toutes les boutiques.
        return slugs.existsById(slug)
                ? new SlugAvailability(slug, false, SlugAvailability.Reason.TAKEN)
                : new SlugAvailability(slug, true, null);
    }

    private static Country openCountry(String code) {
        try {
            Country country = Country.of(code);
            if (country.open()) {
                return country;
            }
        } catch (IllegalArgumentException unknown) {
            // traité comme un pays fermé
        }
        throw new ShopRejectedException(Reason.UNAVAILABLE_COUNTRY);
    }

    Shop create(UUID accountId, CreateShopRequest request) {
        if (request.category() == null || request.template() == null || request.country() == null) {
            throw new ShopRejectedException(Reason.INCOMPLETE);
        }
        Country country = openCountry(request.country());
        String name = request.name() == null ? "" : request.name().strip();
        if (name.length() < 2 || name.length() > 60) {
            throw new ShopRejectedException(Reason.INVALID_NAME);
        }
        if (request.primaryColor() != null
                && !COLOR.matcher(request.primaryColor()).matches()) {
            throw new ShopRejectedException(Reason.INVALID_COLOR);
        }
        var availability = availability(request.slug());
        if (!availability.available()) {
            throw new ShopRejectedException(
                    switch (availability.reason()) {
                        case INVALID -> Reason.INVALID_SLUG;
                        case RESERVED -> Reason.RESERVED_SLUG;
                        case TAKEN -> Reason.SLUG_TAKEN;
                    });
        }

        // L'identifiant est choisi d'avance : la Row-Level Security n'accepte que la boutique courante.
        UUID shopId = Ids.next();
        try {
            return ShopContext.run(
                    shopId,
                    () -> tx.execute(status -> {
                        Shop shop = new Shop(
                                shopId,
                                request.slug(),
                                name,
                                request.category(),
                                request.template(),
                                country,
                                accountId);
                        if (request.primaryColor() != null) {
                            shop.changeTheme(
                                    new ShopTheme(request.primaryColor().toLowerCase(), null));
                        }
                        // Écrits tout de suite : une adresse prise entre-temps échoue ici, avant d'appeler Identité.
                        Shop saved = shops.saveAndFlush(shop);
                        slugs.saveAndFlush(new ShopSlug(request.slug(), shopId));
                        owners.claim(shopId);
                        // Dans la transaction : si l'essai ne peut pas s'ouvrir, la boutique n'est pas créée.
                        events.publishEvent(new ShopCreated(shopId, accountId, country));
                        return saved;
                    }));
        } catch (DataIntegrityViolationException concurrent) {
            // Même adresse demandée au même moment par quelqu'un d'autre (uq_shops_slug).
            throw new ShopRejectedException(Reason.SLUG_TAKEN);
        }
    }
}
