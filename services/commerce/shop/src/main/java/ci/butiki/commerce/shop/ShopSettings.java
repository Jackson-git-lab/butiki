package ci.butiki.commerce.shop;

import ci.butiki.commerce.shop.ShopRejectedException.Reason;
import ci.butiki.commerce.tenancy.MediaAddresses;
import ci.butiki.commerce.tenancy.PublicationGate;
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
    private final PublicationGate gate;
    private final MediaAddresses media;

    ShopSettings(ShopRepository shops, ApplicationEventPublisher events, PublicationGate gate, MediaAddresses media) {
        this.media = media;
        this.shops = shops;
        this.events = events;
        this.gate = gate;
    }

    /** L'événement suit la transaction : un écouteur {@code @TransactionalEventListener} ne le voit qu'au commit. */
    @Transactional
    Shop changeAppearance(AppearanceRequest request) {
        Shop shop = update(
                s -> s.changeAppearance(request.template(), request.theme(), url -> media.isShopMedia(url, s.getId())));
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
        return update(shop -> {
            // Une boutique en pause est encore PUBLISHED : elle ne compte pas comme en ligne.
            boolean alreadyOnline = shop.getStatus() == ShopStatus.PUBLISHED && !shop.isPaused();
            // D'abord les refus propres à la boutique (légal, modération), puis l'abonnement ; le refus annule la
            // transaction, donc le changement de statut.
            shop.publish(Instant.now());
            if (!alreadyOnline && !gate.allowsPublication(shop.getId())) {
                throw new ShopRejectedException(Reason.SUBSCRIPTION_REQUIRED);
            }
        });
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
