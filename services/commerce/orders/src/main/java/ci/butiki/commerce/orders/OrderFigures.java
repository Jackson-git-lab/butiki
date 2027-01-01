package ci.butiki.commerce.orders;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Commandes et volume de toutes les boutiques pour le tableau de bord de l'administration. Les montants restent dans leur
 * devise : rien ne s'additionne d'une devise à l'autre.
 */
@Service
public class OrderFigures {

    @Schema(name = "AdminOrderVolume")
    public record OrderVolume(
            @Schema(requiredMode = RequiredMode.REQUIRED) String currency,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Commandes passées")
            long orders,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Commandes payées, ni annulées ni remboursées")
            long paidOrders,

            @Schema(requiredMode = RequiredMode.REQUIRED, description = "Total des commandes payées, unités mineures")
            long volume) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    OrderFigures(JdbcTemplate jdbc, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    /** Par devise, sur les commandes passées depuis {@code since}. */
    public List<OrderVolume> since(Instant since) {
        String sql = "select o.currency, count(*), count(*) filter (where " + StatsQueries.PAID
                + "), coalesce(sum(o.total_amount) filter (where " + StatsQueries.PAID
                + "), 0) from orders.orders o where o.created_at >= ? group by o.currency order by o.currency";
        return transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            return jdbc.query(
                    sql,
                    (rs, row) -> new OrderVolume(rs.getString(1).strip(), rs.getLong(2), rs.getLong(3), rs.getLong(4)),
                    Timestamp.from(since));
        });
    }
}
