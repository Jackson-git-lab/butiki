package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopPause;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pause pour impayé, demandée par le module abonnements dans sa propre transaction. {@link ShopChanged} vide le
 * cache de la boutique et fait régénérer les pages de la vitrine après le commit.
 */
@Service
class ShopPauses implements ShopPause {

    private final ShopRepository shops;
    private final ApplicationEventPublisher events;

    ShopPauses(ShopRepository shops, ApplicationEventPublisher events) {
        this.shops = shops;
        this.events = events;
    }

    @Override
    @Transactional
    public void pause(UUID shopId, Instant at) {
        change(shopId, shop -> shop.pause(at));
    }

    @Override
    @Transactional
    public void resume(UUID shopId) {
        change(shopId, Shop::resume);
    }

    private void change(UUID shopId, java.util.function.Consumer<Shop> change) {
        if (!shopId.equals(ShopContext.require())) {
            throw new IllegalStateException("La pause se demande dans la boutique concernée");
        }
        Shop shop = shops.findById(shopId).orElseThrow(ShopSettings.ShopNotFoundException::new);
        change.accept(shop);
        shops.saveAndFlush(shop);
        events.publishEvent(new ShopChanged(shopId));
    }
}
