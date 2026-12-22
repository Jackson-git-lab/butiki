package ci.butiki.commerce.orders;

import ci.butiki.commerce.orders.StatsResponse.SalesPoint;
import ci.butiki.commerce.orders.StatsResponse.TopProduct;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Agrégations SQL des statistiques. Chaque requête est paramétrée, filtre sur la boutique et sur une période bornée
 * (index {@code ix_orders_shop_id_created_at}), et ne renvoie qu'un nombre limité de lignes ; la Row-Level Security
 * ajoute son propre filtre. À appeler dans une transaction de la boutique courante.
 */
@Component
class StatsQueries {

    /**
     * Commande réellement payée : en ligne, dès le paiement ; à la livraison, une fois remise au client. Annulées et
     * remboursées n'en font jamais partie.
     */
    private static final String PAID = """
            ((o.payment_method <> 'CASH_ON_DELIVERY'
                  and o.status in ('PAID', 'PREPARING', 'SHIPPED', 'DELIVERED'))
              or (o.payment_method = 'CASH_ON_DELIVERY' and o.status = 'DELIVERED'))
            """;

    private static final String IN_PERIOD = "o.shop_id = ? and o.created_at >= ? and o.created_at < ?";

    private final JdbcTemplate jdbc;

    StatsQueries(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Ventes (nombre et chiffre d'affaires) de la période. */
    StatsResponse.SalesTotals totals(UUID shopId, Instant start, Instant end) {
        return jdbc.queryForObject(
                "select count(*), coalesce(sum(o.total_amount), 0) from orders.orders o where " + IN_PERIOD + " and "
                        + PAID,
                (rs, row) -> {
                    long count = rs.getLong(1);
                    long revenue = rs.getLong(2);
                    return new StatsResponse.SalesTotals(count, revenue, count == 0 ? 0 : revenue / count);
                },
                shopId,
                Timestamp.from(start),
                Timestamp.from(end));
    }

    /** Ventes par jour, semaine ou mois (jours locaux de {@code zone}) ; les points sans vente sont absents. */
    List<SalesPoint> series(UUID shopId, Instant start, Instant end, ZoneId zone, StatsPeriod.Granularity granularity) {
        return jdbc.query(
                """
                select date_trunc(cast(? as text), o.created_at at time zone cast(? as text))::date as bucket,
                       count(*), coalesce(sum(o.total_amount), 0)
                from orders.orders o
                where %s and %s
                group by 1
                order by 1
                """.formatted(IN_PERIOD, PAID),
                (rs, row) -> new SalesPoint(rs.getObject(1, LocalDate.class), rs.getLong(2), rs.getLong(3)),
                granularity.sqlUnit(),
                zone.getId(),
                shopId,
                Timestamp.from(start),
                Timestamp.from(end));
    }

    /** Commandes créées sur la période, par statut et selon qu'elles se paient en ligne ou à la livraison. */
    List<StatusRow> statuses(UUID shopId, Instant start, Instant end) {
        return jdbc.query(
                """
                select o.status, o.payment_method = 'CASH_ON_DELIVERY' as on_delivery, count(*)
                from orders.orders o
                where %s
                group by o.status, on_delivery
                """.formatted(IN_PERIOD),
                (rs, row) -> new StatusRow(OrderStatus.valueOf(rs.getString(1)), rs.getBoolean(2), rs.getLong(3)),
                shopId,
                Timestamp.from(start),
                Timestamp.from(end));
    }

    /** Les {@code limit} produits les plus vendus (en quantité) parmi les ventes de la période. */
    List<TopProduct> topProducts(UUID shopId, Instant start, Instant end, int limit) {
        return jdbc.query(
                """
                select l.product_id,
                       (array_agg(l.product_name order by o.created_at desc))[1],
                       sum(l.quantity),
                       sum(l.quantity * l.unit_price_amount)
                from orders.order_lines l
                join orders.orders o on o.shop_id = l.shop_id and o.id = l.order_id
                where %s and %s
                group by l.product_id
                order by 3 desc, 4 desc, 1
                limit ?
                """.formatted(IN_PERIOD, PAID),
                (rs, row) -> new TopProduct(rs.getObject(1, UUID.class), rs.getString(2), rs.getLong(3), rs.getLong(4)),
                shopId,
                Timestamp.from(start),
                Timestamp.from(end),
                limit);
    }

    record StatusRow(OrderStatus status, boolean onDelivery, long count) {}
}
