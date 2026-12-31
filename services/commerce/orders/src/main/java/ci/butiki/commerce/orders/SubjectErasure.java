package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopContext;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Efface d'une boutique à l'autre l'identité d'une personne qui supprime son compte. Même règle de rapprochement que
 * l'export ({@link SubjectData}) : ses commandes, et une fiche entière seulement si son contact vérifié la désigne. Les
 * montants restent ; le blocage de son numéro est levé. Aucun état gardé : refaire donne le même résultat.
 */
@Service
public class SubjectErasure {

    static final int BATCH = 500;

    private final SubjectData subjects;
    private final MerchantCustomers merchantCustomers;
    private final OrderRepository orders;
    private final BlockedPhones blockedPhones;
    private final TransactionTemplate readOnly;

    SubjectErasure(
            SubjectData subjects,
            MerchantCustomers merchantCustomers,
            OrderRepository orders,
            BlockedPhones blockedPhones,
            PlatformTransactionManager transactionManager) {
        this.subjects = subjects;
        this.merchantCustomers = merchantCustomers;
        this.orders = orders;
        this.blockedPhones = blockedPhones;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
    }

    /**
     * @param phone téléphone vérifié, ou {@code null}
     * @param email e-mail vérifié, ou {@code null}
     * @return faux si une commande est en cours : rien n'est effacé, sauf ce qui l'était avant qu'elle apparaisse
     */
    public boolean erase(UUID accountId, String phone, String email) {
        Map<UUID, SubjectData.Matches> found = subjects.discover(accountId, phone, email);
        // Tout est vérifié avant le premier effacement.
        boolean busy = found.entrySet().stream()
                .anyMatch(shop -> ShopContext.run(shop.getKey(), () -> inProgress(accountId, phone, shop.getValue())));
        if (busy) {
            return false;
        }
        try {
            found.forEach((shopId, matches) -> ShopContext.run(shopId, () -> {
                matches.customers.forEach(merchantCustomers::erase);
                while (merchantCustomers.eraseOrdersOf(accountId, phone, BATCH) == BATCH) {
                    // Lot suivant.
                }
                blockedPhones.forget(phone);
            }));
        } catch (CustomerRejectedException e) {
            if (e.reason() != CustomerRejectedException.Reason.ORDERS_IN_PROGRESS) {
                throw e;
            }
            return false;
        }
        return true;
    }

    private boolean inProgress(UUID accountId, String phone, SubjectData.Matches matches) {
        return Boolean.TRUE.equals(readOnly.execute(tx -> {
            if (!matches.customers.isEmpty()
                    && orders.findByShopCustomerIdIn(matches.customers).stream()
                            .anyMatch(order -> OrderStatus.IN_PROGRESS.contains(order.getStatus()))) {
                return true;
            }
            // La commande d'un autre compte passée avec ce numéro ne retient pas la suppression.
            return !matches.orders.isEmpty()
                    && orders.findByIdIn(matches.orders).stream()
                            .filter(order -> OrderStatus.IN_PROGRESS.contains(order.getStatus()))
                            .anyMatch(order -> order.getCustomer().accountId() == null
                                    ? phone != null
                                            && phone.equals(order.getCustomer().phone())
                                    : accountId.equals(order.getCustomer().accountId()));
        }));
    }
}
