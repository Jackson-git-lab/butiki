package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopLifecycle;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Fermeture d'une boutique, côté commandes : une commande en cours la retient, puis l'identité des clients est effacée
 * comme à leur demande, la liste des numéros bloqués et les points de retrait
 * supprimés. Montants, produits et dates restent.
 */
@Component
class OrdersShopLifecycle implements ShopLifecycle {

    private static final int BATCH = 100;

    private final OrderRepository orders;
    private final MerchantCustomers merchantCustomers;

    private final BlockedPhones blockedPhones;

    private final PickupPoints pickupPoints;

    OrdersShopLifecycle(
            OrderRepository orders,
            MerchantCustomers merchantCustomers,
            BlockedPhones blockedPhones,
            PickupPoints pickupPoints) {
        this.orders = orders;
        this.merchantCustomers = merchantCustomers;
        this.blockedPhones = blockedPhones;
        this.pickupPoints = pickupPoints;
    }

    @Override
    public boolean blocksClosure(UUID shopId) {
        return orders.existsByStatusIn(OrderStatus.IN_PROGRESS);
    }

    /** Une transaction par client, puis par lot de commandes sans fiche : une reprise repart de ce qui reste. */
    @Override
    public boolean purge(UUID shopId) {
        // Une commande relancée par un paiement tardif : son client doit rester joignable.
        if (merchantCustomers.hasOrdersInProgress()) {
            return false;
        }
        List<UUID> batch;
        do {
            batch = merchantCustomers.customersToErase(BATCH);
            batch.forEach(merchantCustomers::erase);
        } while (batch.size() == BATCH);
        while (merchantCustomers.eraseUnattachedOrders(BATCH) == BATCH) {
            // Lot suivant.
        }
        blockedPhones.forgetAll();
        pickupPoints.forgetAll();
        return true;
    }
}
