package ci.butiki.commerce.catalog;

import ci.butiki.commerce.tenancy.ShopContext;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Réservation par SQL direct, sans entité JPA : le stock se décrémente en une instruction conditionnelle, jamais
 * en lisant puis en réécrivant.
 *
 * <p>Le produit est protégé par sa colonne {@code version}, la même que celle de l'édition par le commerçant :
 * une modification faite avec une version périmée est refusée (409). Une réservation qui perd la course relit et
 * réessaie tout de suite dans la même transaction ; passé {@link #MAX_CONFLICTS} échecs, c'est une
 * {@link StockBusyException}. Les produits sont toujours pris dans le même ordre (identifiant, puis variantes),
 * pour que deux commandes aux mêmes articles dans un ordre différent ne s'attendent jamais l'une l'autre.
 */
@Service
class CatalogStockReservations implements StockReservations {

    static final String STOCK_RESERVED = "commerce.stock.reserved";
    static final int MAX_CONFLICTS = 5;

    private final JdbcTemplate jdbc;
    private final OutboxEventRepository outbox;
    private final ApplicationEventPublisher events;
    private final StockProperties properties;
    private final Clock clock;

    CatalogStockReservations(
            JdbcTemplate jdbc,
            OutboxEventRepository outbox,
            ApplicationEventPublisher events,
            StockProperties properties,
            Clock clock) {
        this.jdbc = jdbc;
        this.outbox = outbox;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public Duration onlinePaymentHold() {
        return properties.reservationTtl();
    }

    @Override
    @Transactional
    public Instant reserve(UUID orderId, List<Line> lines, Duration hold) {
        UUID shopId = ShopContext.require();
        Instant now = clock.instant();
        Instant expiresAt = hold == null ? null : now.plus(hold);
        int created = jdbc.update("""
                insert into catalog.stock_reservations (shop_id, order_id, status, expires_at)
                values (?, ?, 'ACTIVE', ?)
                on conflict do nothing
                """, shopId, orderId, expiresAt == null ? null : Timestamp.from(expiresAt));
        if (created == 0) {
            return null;
        }

        Map<UUID, Demand> demand = group(lines);
        List<Line> missing = new ArrayList<>();
        for (var entry : demand.entrySet()) {
            take(shopId, entry.getKey(), entry.getValue(), missing);
        }
        if (!missing.isEmpty()) {
            throw new StockUnavailableException(missing);
        }

        List<Object[]> rows = new ArrayList<>();
        for (var entry : demand.entrySet()) {
            Demand d = entry.getValue();
            if (d.plain > 0) {
                rows.add(new Object[] {shopId, orderId, entry.getKey(), null, d.plain});
            }
            d.variants.forEach((variantId, quantity) ->
                    rows.add(new Object[] {shopId, orderId, entry.getKey(), variantId, quantity}));
        }
        jdbc.batchUpdate("""
                insert into catalog.stock_reservation_lines (shop_id, order_id, product_id, variant_id, quantity)
                values (?, ?, ?, ?, ?)
                """, rows);

        if (expiresAt != null) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("orderId", orderId.toString());
            data.put("expiresAt", expiresAt.toString());
            outbox.save(new OutboxEvent(shopId, STOCK_RESERVED, 1, data, now));
        }
        return expiresAt;
    }

    @Override
    @Transactional
    public void release(UUID orderId) {
        UUID shopId = ShopContext.require();
        if (close(shopId, orderId, "RELEASED") == 1) {
            giveBack(shopId, orderId);
        }
    }

    @Override
    @Transactional
    public void consume(UUID orderId) {
        close(ShopContext.require(), orderId, "CONSUMED");
    }

    @Override
    @Transactional
    public void lock(UUID orderId) {
        jdbc.queryForList(
                "select status from catalog.stock_reservations where shop_id = ? and order_id = ? for update",
                ShopContext.require(),
                orderId);
    }

    @Override
    @Transactional
    public void retake(UUID orderId) {
        UUID shopId = ShopContext.require();
        int retaken = jdbc.update("""
                update catalog.stock_reservations set status = 'CONSUMED'
                where shop_id = ? and order_id = ? and status = 'EXPIRED'
                """, shopId, orderId);
        if (retaken == 0) {
            throw new IllegalStateException("Aucune réservation expirée pour la commande " + orderId);
        }
        List<Line> missing = new ArrayList<>();
        for (var entry : group(reservedLines(shopId, orderId)).entrySet()) {
            take(shopId, entry.getKey(), entry.getValue(), missing);
        }
        if (!missing.isEmpty()) {
            throw new StockUnavailableException(missing);
        }
    }

    /**
     * Rend le stock d'une réservation échue, si elle l'est toujours et qu'aucune autre instance ne la traite
     * (verrou {@code SKIP LOCKED}). À appeler dans une transaction ouverte pour la boutique.
     *
     * @return {@code true} si cette instance l'a fait expirer
     */
    boolean expire(UUID orderId, Instant now) {
        UUID shopId = ShopContext.require();
        List<Map<String, Object>> due = jdbc.queryForList("""
                select order_id from catalog.stock_reservations
                where shop_id = ? and order_id = ? and status = 'ACTIVE' and expires_at <= ?
                for update skip locked
                """, shopId, orderId, Timestamp.from(now));
        if (due.isEmpty()) {
            return false;
        }
        close(shopId, orderId, "EXPIRED");
        giveBack(shopId, orderId);
        events.publishEvent(new StockReservationExpired(shopId, orderId));
        return true;
    }

    /** ACTIVE → {@code status}, une seule fois : un second appel ne trouve plus rien à changer. */
    private int close(UUID shopId, UUID orderId, String status) {
        return jdbc.update("""
                update catalog.stock_reservations set status = ?
                where shop_id = ? and order_id = ? and status = 'ACTIVE'
                """, status, shopId, orderId);
    }

    /** Prend le stock d'un produit, puis celui de ses variantes ; les lignes impossibles vont dans {@code missing}. */
    private void take(UUID shopId, UUID productId, Demand demand, List<Line> missing) {
        int conflicts = 0;
        while (true) {
            List<Map<String, Object>> row = jdbc.queryForList(
                    "select version, stock_quantity from catalog.products where shop_id = ? and id = ?",
                    shopId,
                    productId);
            if (row.isEmpty() || ((Number) row.getFirst().get("stock_quantity")).intValue() < demand.total()) {
                demand.lines(productId).forEach(missing::add);
                return;
            }
            long version = ((Number) row.getFirst().get("version")).longValue();
            int updated = jdbc.update("""
                    update catalog.products set stock_quantity = stock_quantity - ?, version = version + 1
                    where shop_id = ? and id = ? and version = ? and stock_quantity >= ?
                    """, demand.total(), shopId, productId, version, demand.total());
            if (updated == 1) {
                break;
            }
            // Le stock suffisait à la lecture : quelqu'un a modifié le produit entre-temps, on relit.
            if (++conflicts >= MAX_CONFLICTS) {
                throw new StockBusyException();
            }
        }
        for (var variant : demand.variants.entrySet()) {
            int updated = jdbc.update("""
                    update catalog.product_variants set stock_quantity = stock_quantity - ?
                    where shop_id = ? and id = ? and stock_quantity >= ?
                    """, variant.getValue(), shopId, variant.getKey(), variant.getValue());
            if (updated == 0) {
                missing.add(new Line(productId, variant.getKey(), variant.getValue()));
            }
        }
    }

    private List<Line> reservedLines(UUID shopId, UUID orderId) {
        return jdbc
                .queryForList(
                        "select product_id, variant_id, quantity from catalog.stock_reservation_lines"
                                + " where shop_id = ? and order_id = ?",
                        shopId,
                        orderId)
                .stream()
                .map(row -> new Line(
                        (UUID) row.get("product_id"),
                        (UUID) row.get("variant_id"),
                        ((Number) row.get("quantity")).intValue()))
                .toList();
    }

    private void giveBack(UUID shopId, UUID orderId) {
        for (var entry : group(reservedLines(shopId, orderId)).entrySet()) {
            Demand d = entry.getValue();
            jdbc.update("""
                    update catalog.products set stock_quantity = stock_quantity + ?, version = version + 1
                    where shop_id = ? and id = ?
                    """, d.total(), shopId, entry.getKey());
            for (var variant : d.variants.entrySet()) {
                jdbc.update("""
                        update catalog.product_variants set stock_quantity = stock_quantity + ?
                        where shop_id = ? and id = ?
                        """, variant.getValue(), shopId, variant.getKey());
            }
        }
    }

    /** Regroupe par produit, dans l'ordre des identifiants ; une même ligne demandée deux fois est additionnée. */
    private static Map<UUID, Demand> group(List<Line> lines) {
        Map<UUID, Demand> demand = new TreeMap<>();
        for (Line line : lines) {
            Demand d = demand.computeIfAbsent(line.productId(), id -> new Demand());
            if (line.variantId() == null) {
                d.plain += line.quantity();
            } else {
                d.variants.merge(line.variantId(), line.quantity(), Integer::sum);
            }
        }
        return demand;
    }

    /** Ce qu'il faut d'un produit : quantité sans variante, et par variante. */
    private static final class Demand {
        int plain;
        final Map<UUID, Integer> variants = new TreeMap<>();

        int total() {
            return plain
                    + variants.values().stream().mapToInt(Integer::intValue).sum();
        }

        List<Line> lines(UUID productId) {
            List<Line> lines = new ArrayList<>();
            if (plain > 0) {
                lines.add(new Line(productId, null, plain));
            }
            variants.forEach((variantId, quantity) -> lines.add(new Line(productId, variantId, quantity)));
            return lines;
        }
    }
}
