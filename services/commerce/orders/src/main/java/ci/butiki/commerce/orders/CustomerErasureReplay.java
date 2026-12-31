package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopContext;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Rejoue l'effacement d'un client revenu avec la restauration d'une sauvegarde. */
@Service
public class CustomerErasureReplay {

    public enum Result {
        /** Effacé, ou déjà effacé. */
        DONE,
        /** Une commande restaurée est en cours : rien n'est effacé. */
        PENDING,
        /** La fiche n'existe pas dans la sauvegarde restaurée. */
        ABSENT
    }

    private final MerchantCustomers customers;

    CustomerErasureReplay(MerchantCustomers customers) {
        this.customers = customers;
    }

    public Result replay(UUID shopId, UUID customerId) {
        try {
            ShopContext.run(shopId, () -> customers.erase(customerId));
            return Result.DONE;
        } catch (CustomerRejectedException e) {
            return switch (e.reason()) {
                case NOT_FOUND -> Result.ABSENT;
                case ORDERS_IN_PROGRESS -> Result.PENDING;
                default -> throw e;
            };
        }
    }
}
