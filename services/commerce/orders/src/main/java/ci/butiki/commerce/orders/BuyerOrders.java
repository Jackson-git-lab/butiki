package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Les commandes qu'un compte a passées dans une boutique. Seul le compte rattaché à la commande compte : jamais la
 * fiche client, liée par un numéro saisi et non vérifié, dont les adresses peuvent être celles d'un autre.
 */
@Service
class BuyerOrders {

    static final int PAGE_SIZE = 10;
    static final int ADDRESSES = 5;

    private final OrderRepository orders;
    private final ShopDirectory directory;
    private final TransactionTemplate readOnly;

    BuyerOrders(OrderRepository orders, ShopDirectory directory, PlatformTransactionManager transactionManager) {
        this.orders = orders;
        this.directory = directory;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
    }

    BuyerOrderPage list(UUID accountId, String slug, int page) {
        return inShop(slug, () -> {
            var found = orders.findByCustomerAccountIdOrderByCreatedAtDescIdDesc(
                    accountId, PageRequest.of(Math.max(page, 0), PAGE_SIZE));
            return new BuyerOrderPage(
                    found.getContent().stream().map(BuyerOrderSummary::of).toList(),
                    found.getNumber(),
                    found.getSize(),
                    found.getTotalElements(),
                    found.getTotalPages());
        });
    }

    /** Une commande d'un autre compte est inconnue, comme une commande qui n'existe pas. */
    PlacedOrderResponse detail(UUID accountId, String slug, UUID orderId) {
        return inShop(
                slug,
                () -> orders.findById(new OrderKey(ShopContext.require(), orderId))
                        .filter(order -> accountId.equals(order.getCustomer().accountId()))
                        .map(order -> PlacedOrderResponse.of(order, null, null))
                        .orElseThrow(() -> new BuyerNotFoundException("order.not-found", "Commande introuvable")));
    }

    List<BuyerAddress> addresses(UUID accountId, String slug) {
        return inShop(slug, () -> orders.recentAddresses(accountId, DeliveryQuote.Method.HOME, Limit.of(ADDRESSES)));
    }

    /** La boutique est posée avant la transaction : c'est elle que PostgreSQL reçoit pour la Row-Level Security. */
    private <T> T inShop(String slug, Supplier<T> read) {
        UUID shopId = directory
                .publishedShopId(slug.strip().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new BuyerNotFoundException("shop.not-found", "Boutique introuvable"));
        return ShopContext.run(shopId, () -> readOnly.execute(status -> read.get()));
    }
}
