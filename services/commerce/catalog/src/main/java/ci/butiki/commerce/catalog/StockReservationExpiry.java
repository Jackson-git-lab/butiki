package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.ShopContext;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Rend le stock des commandes à payer en ligne qui n'ont pas été payées à temps.
 *
 * <p>Toutes les instances de l'application font ce travail : chaque réservation est prise avec
 * {@code FOR UPDATE SKIP LOCKED}, une seule instance la traite. La liste des réservations échues se lit sans
 * verrou ni boutique (l'en-tête n'a pas de Row-Level Security) ; chacune est ensuite traitée dans sa propre
 * transaction, ouverte <b>dans</b> le contexte de sa boutique pour que PostgreSQL la connaisse. Les commandes
 * annulent la commande impayée en écoutant {@link StockReservationExpired}.
 */
public class StockReservationExpiry {

    private static final Logger LOG = LoggerFactory.getLogger(StockReservationExpiry.class);
    /** Une réservation échue depuis plus longtemps que cela, et toujours active, compte dans le retard. */
    private static final Duration OVERDUE_AFTER = Duration.ofMinutes(1);

    private final JdbcTemplate jdbc;
    private final CatalogStockReservations reservations;
    private final TransactionOperations transactions;
    private final Clock clock;
    private final int batchSize;
    private final Counter expired;

    StockReservationExpiry(
            JdbcTemplate jdbc,
            CatalogStockReservations reservations,
            TransactionOperations transactions,
            Clock clock,
            MeterRegistry meters,
            StockProperties properties) {
        this.jdbc = jdbc;
        this.reservations = reservations;
        this.transactions = transactions;
        this.clock = clock;
        this.batchSize = properties.expiry().batchSize();
        this.expired = Counter.builder("butiki.stock.reservations.expired")
                .description("Réservations de stock expirées faute de paiement")
                .register(meters);
        Gauge.builder("butiki.stock.reservations.overdue", this, StockReservationExpiry::overdue)
                .description("Réservations échues depuis plus d'une minute et pas encore traitées")
                .register(meters);
    }

    @Scheduled(fixedDelayString = "${butiki.stock.expiry.interval:30s}")
    void run() {
        try {
            expireDue();
        } catch (RuntimeException e) {
            LOG.warn("Expiration des réservations de stock impossible : {}", e.toString());
        }
    }

    /** Traite les réservations échues, par lots, et dit combien cette instance en a fait expirer. */
    public int expireDue() {
        int total = 0;
        int processed;
        do {
            Instant now = clock.instant();
            List<Map<String, Object>> batch = jdbc.queryForList("""
                    select shop_id, order_id from catalog.stock_reservations
                    where status = 'ACTIVE' and expires_at is not null and expires_at <= ?
                    order by expires_at
                    limit ?
                    """, Timestamp.from(now), batchSize);
            processed = 0;
            for (Map<String, Object> row : batch) {
                UUID shopId = (UUID) row.get("shop_id");
                UUID orderId = (UUID) row.get("order_id");
                if (expireOne(shopId, orderId, now)) {
                    processed++;
                }
            }
            total += processed;
        } while (processed == batchSize);
        return total;
    }

    private boolean expireOne(UUID shopId, UUID orderId, Instant now) {
        try {
            Boolean done =
                    ShopContext.run(shopId, () -> transactions.execute(status -> reservations.expire(orderId, now)));
            if (Boolean.TRUE.equals(done)) {
                expired.increment();
                return true;
            }
        } catch (RuntimeException e) {
            // Une réservation en échec ne bloque pas les autres ; elle sera reprise au prochain passage.
            LOG.warn("Réservation {} non expirée : {}", orderId, e.toString());
        }
        return false;
    }

    private double overdue() {
        Integer count = jdbc.queryForObject(
                """
                select count(*) from catalog.stock_reservations
                where status = 'ACTIVE' and expires_at is not null and expires_at <= ?
                """, Integer.class, Timestamp.from(clock.instant().minus(OVERDUE_AFTER)));
        return count == null ? 0 : count;
    }
}
