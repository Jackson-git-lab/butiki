package ci.butiki.payments.payment;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Commandes annulées chez Commerce, par boutique. */
@Repository
public class CancelledOrders {

    private final JdbcTemplate jdbc;

    CancelledOrders(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Sans effet si l'annulation est déjà connue. */
    void add(UUID shopId, UUID orderId) {
        jdbc.update(
                "insert into payments.cancelled_orders (shop_id, order_id) values (?, ?) on conflict do nothing",
                shopId,
                orderId);
    }

    public boolean contains(UUID shopId, UUID orderId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists (select 1 from payments.cancelled_orders where shop_id = ? and order_id = ?)",
                Boolean.class,
                shopId,
                orderId));
    }
}
