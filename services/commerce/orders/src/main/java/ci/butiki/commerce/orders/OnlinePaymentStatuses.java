package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopContext;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

/** Lit et écrit {@code orders.online_payment_status}, sous la Row-Level Security de la boutique. */
@Repository
class OnlinePaymentStatuses {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    OnlinePaymentStatuses(JdbcTemplate jdbc, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    /** Sans effet si un changement plus récent est déjà enregistré : les messages peuvent arriver deux fois. */
    void apply(UUID shopId, OnlinePaymentStatus status, Instant changedAt) {
        ShopContext.run(
                shopId,
                () -> transactions.executeWithoutResult(
                        tx -> jdbc.update("""
                insert into orders.online_payment_status (shop_id, status, changed_at) values (?, ?, ?)
                on conflict (shop_id) do update set status = excluded.status, changed_at = excluded.changed_at
                where orders.online_payment_status.changed_at < excluded.changed_at
                """, shopId, status.name(), Timestamp.from(changedAt))));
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
