package ci.butiki.commerce.subscriptions;

import ci.butiki.commerce.tenancy.ShopLifecycle;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Fermeture et réouverture d'une boutique, côté abonnement. Les factures restent. */
@Component
class SubscriptionShopLifecycle implements ShopLifecycle {

    private final Subscriptions subscriptions;

    SubscriptionShopLifecycle(Subscriptions subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Override
    public void closed(UUID shopId, String actor) {
        subscriptions.close(shopId, actor);
    }

    @Override
    public void reopened(UUID shopId, String actor) {
        subscriptions.reopen(shopId, actor);
    }
}
