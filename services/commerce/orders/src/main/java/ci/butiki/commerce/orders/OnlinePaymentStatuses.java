package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import ci.butiki.commerce.tenancy.ShopProfile;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

/** Lit et écrit {@code orders.online_payment_status}, sous la Row-Level Security de la boutique. */
@Repository
class OnlinePaymentStatuses {

    static final String SHOP_PAYMENT_READY = "commerce.shop.payment-ready";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final ShopDirectory directory;
    private final OrderEventRepository outbox;

    OnlinePaymentStatuses(
            JdbcTemplate jdbc, TransactionTemplate transactions, ShopDirectory directory, OrderEventRepository outbox) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.directory = directory;
        this.outbox = outbox;
    }

    /**
     * Sans effet si un changement plus récent est déjà enregistré : les messages peuvent arriver deux fois. Un passage à
     * {@code READY} est annoncé dans la même transaction, avec le contact du commerçant.
     */
    void apply(UUID shopId, OnlinePaymentStatus status, Instant changedAt) {
        ShopContext.run(
                shopId,
                () -> transactions.executeWithoutResult(tx -> {
                    int changed = jdbc.update("""
                            insert into orders.online_payment_status (shop_id, status, changed_at) values (?, ?, ?)
                            on conflict (shop_id) do update set status = excluded.status,
                                changed_at = excluded.changed_at
                            where orders.online_payment_status.changed_at < excluded.changed_at
                            """, shopId, status.name(), Timestamp.from(changedAt));
                    if (changed == 1 && status == OnlinePaymentStatus.READY) {
                        directory.profileOf(shopId).ifPresent(shop -> announceReady(shopId, shop, changedAt));
                    }
                }));
    }

    private void announceReady(UUID shopId, ShopProfile shop, Instant changedAt) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("shopCountry", shop.country().code());
        if (shop.contactPhone() != null) {
            data.put("merchant", Orders.merchant(shop));
        }
        outbox.save(new OrderEvent(shopId, SHOP_PAYMENT_READY, 1, data, changedAt));
    }

    OnlinePaymentStatus of(UUID shopId) {
        return ShopContext.run(
                shopId,
                () -> transactions.execute(tx -> jdbc
                        .queryForList(
                                "select status from orders.online_payment_status where shop_id = ?",
                                String.class,
                                shopId)
                        .stream()
                        .map(OnlinePaymentStatus::valueOf)
                        .findFirst()
                        .orElse(OnlinePaymentStatus.NONE)));
    }
}
