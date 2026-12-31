package ci.butiki.commerce.orders;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Opérations comptables lues dans l'historique des statuts. La requête filtre sur la boutique et une période, et ne
 * rend pas plus de {@code limit} lignes ; la Row-Level Security ajoute son filtre. À appeler dans une transaction de
 * la boutique courante.
 */
@Component
class SalesExportQueries {

    private final JdbcTemplate jdbc;

    SalesExportQueries(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Ventes (paiement en ligne reçu, ou commande à la livraison remise au client) et remboursements, dans l'ordre
     * où ils ont eu lieu. Une commande remboursée plus tard garde sa vente.
     */
    List<Operation> operations(UUID shopId, Instant start, Instant end, int limit) {
        return jdbc.query(
                """
                select c.changed_at, c.to_status, c.reason, o.number, o.payment_method, o.subtotal_amount,
                       o.discount_amount, o.delivery_amount, o.total_amount, o.payment_fee_amount, o.payable_amount,
                       o.promo_code, o.currency
                from orders.order_status_changes c
                join orders.orders o on o.shop_id = c.shop_id and o.id = c.order_id
                where c.shop_id = ? and c.changed_at >= ? and c.changed_at < ?
                  and (c.to_status = 'REFUNDED'
                       or (c.to_status = 'PAID' and o.payment_method <> 'CASH_ON_DELIVERY')
                       or (c.to_status = 'DELIVERED' and o.payment_method = 'CASH_ON_DELIVERY'))
                order by c.changed_at, o.number, c.position
                limit ?
                """,
                (rs, row) -> new Operation(
                        rs.getTimestamp("changed_at").toInstant(),
                        OrderStatus.valueOf(rs.getString("to_status")),
                        rs.getString("reason"),
                        rs.getString("number"),
                        PaymentMethod.valueOf(rs.getString("payment_method")),
                        rs.getLong("subtotal_amount"),
                        rs.getLong("discount_amount"),
                        rs.getLong("delivery_amount"),
                        rs.getLong("total_amount"),
                        rs.getLong("payment_fee_amount"),
                        rs.getLong("payable_amount"),
                        rs.getString("promo_code"),
                        rs.getString("currency")),
                shopId,
                Timestamp.from(start),
                Timestamp.from(end),
                limit);
    }

    /**
     * @param at quand le paiement, la remise au client ou le remboursement a été enregistré
     * @param status PAID ou DELIVERED pour une vente, REFUNDED pour un remboursement
     * @param reason mode de remboursement ; null pour une vente
     */
    record Operation(
            Instant at,
            OrderStatus status,
            String reason,
            String number,
            PaymentMethod paymentMethod,
            long subtotal,
            long discount,
            long delivery,
            long total,
            long fee,
            long payable,
            String promoCode,
            String currency) {}
}
