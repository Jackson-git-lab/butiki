package ci.butiki.commerce.shop;

import ci.butiki.commerce.tenancy.ShopLifecycle;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Efface les publicités d'une boutique fermée, en même temps que ses images. Sûr à rejouer. */
@Component
class ShopAdsLifecycle implements ShopLifecycle {

    private final ShopAdRepository ads;
    private final ShopAdSettingsRepository settings;
    private final TransactionTemplate transactions;

    ShopAdsLifecycle(ShopAdRepository ads, ShopAdSettingsRepository settings, TransactionTemplate transactions) {
        this.ads = ads;
        this.settings = settings;
        this.transactions = transactions;
    }

    @Override
    public boolean purge(UUID shopId) {
        transactions.executeWithoutResult(status -> {
            ads.deleteAll(ads.findAllByOrderByKindAscPositionAsc());
            settings.findById(shopId).ifPresent(settings::delete);
        });
        return true;
    }
}
