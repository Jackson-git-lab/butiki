package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Instant;
import java.util.function.Consumer;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Réglages de la boutique courante : apparence, informations légales et publication. Chaque méthode s'exécute dans une
 * transaction de la boutique courante ; la Row-Level Security ne laisse voir et modifier qu'elle.
 */
@Service
class ShopSettings {

    private final ShopRepository shops;
    private final ApplicationEventPublisher events;

    ShopSettings(ShopRepository shops, ApplicationEventPublisher events) {
        this.shops = shops;
        this.events = events;
    }

    /** L'événement suit la transaction : un écouteur {@code @TransactionalEventListener} ne le voit qu'au commit. */
    @Transactional
    Shop changeAppearance(AppearanceRequest request) {
        Shop shop = update(s -> s.changeAppearance(request.template(), request.theme()));
        events.publishEvent(new ShopAppearanceChanged(
                shop.getId(), shop.getSlug(), shop.getTheme().currentRevision()));
        return shop;
    }

    @Transactional
    Shop changeLegal(SellerLegalInfo info) {
        return update(shop -> shop.changeLegal(info));
    }

    @Transactional
    Shop publish() {
        return update(shop -> shop.publish(Instant.now()));
    }

    @Transactional
    Shop unpublish() {
        return update(Shop::unpublish);
    }

    private Shop update(Consumer<Shop> change) {
        Shop shop = shops.findById(ShopContext.require()).orElseThrow(ShopNotFoundException::new);
        change.accept(shop);
        // saveAndFlush : un refus de la base (contrainte) remonte ici, pas après la réponse.
        Shop saved = shops.saveAndFlush(shop);
        events.publishEvent(new ShopChanged(saved.getId()));
        return saved;
    }

    /** La boutique du chemin n'existe pas, ou plus. */
    static class ShopNotFoundException extends RuntimeException {}
}
