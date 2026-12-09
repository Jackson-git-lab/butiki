package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Instant;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Réglages de la boutique courante : informations légales et publication. Chaque méthode s'exécute dans une
 * transaction de la boutique courante ; la Row-Level Security ne laisse voir et modifier qu'elle.
 */
@Service
class ShopSettings {

    private final ShopRepository shops;

    ShopSettings(ShopRepository shops) {
        this.shops = shops;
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
        return shops.saveAndFlush(shop);
    }

    /** La boutique du chemin n'existe pas, ou plus. */
    static class ShopNotFoundException extends RuntimeException {}
}
