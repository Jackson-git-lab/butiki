package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import ci.butiki.commerce.catalog.StockReservations.Line;
import ci.butiki.commerce.tenancy.ShopContext;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

class CatalogStockReservationsTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    private final UUID shopId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();

    private final Database db = new Database();
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class, db);
    private final OutboxEventRepository outbox = mock(OutboxEventRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final StockProperties properties =
            new StockProperties(Duration.ofMinutes(15), new StockProperties.Expiry(true, Duration.ofSeconds(30), 50));
    private final CatalogStockReservations reservations =
            new CatalogStockReservations(jdbc, outbox, events, properties, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void takesTheStockAndBumpsTheVersionOfTheProduct() {
        db.products.put(productId, new int[] {5, 3});

        reserve(List.of(new Line(productId, null, 2)), null);

        assertThat(db.products.get(productId)).containsExactly(6, 1);
        assertThat(db.lines).containsExactly(List.of(productId, "-", 2));
        assertThat(db.reservations.get(orderId)).isEqualTo("ACTIVE");
        verify(outbox, never()).save(any());
        assertThat(db.expiresAt).isNull();
    }

    @Test
    void anOnlinePaymentExpiresAndAnnouncesTheReservation() {
        db.products.put(productId, new int[] {0, 3});

        reserve(List.of(new Line(productId, null, 1)), Duration.ofMinutes(15));

        assertThat(db.expiresAt).isEqualTo(Timestamp.from(NOW.plus(Duration.ofMinutes(15))));
        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outbox).save(captor.capture());
        assertThat(captor.getValue().getType()).isEqualTo("commerce.stock.reserved");
        assertThat(captor.getValue().getPayload())
                .containsEntry("orderId", orderId.toString())
                .containsEntry("expiresAt", "2026-12-10T10:15:00Z");
    }

    @Test
    void aVariantAndItsProductAreTakenTogether() {
        db.products.put(productId, new int[] {1, 10});
        db.variants.put(variantId, 4);

        reserve(List.of(new Line(productId, variantId, 3)), null);

        assertThat(db.products.get(productId)[1]).isEqualTo(7);
        assertThat(db.variants.get(variantId)).isEqualTo(1);
        assertThat(db.lines).containsExactly(List.of(productId, variantId, 3));
    }

    @Test
    void theSameLineAskedTwiceIsAddedUp() {
        db.products.put(productId, new int[] {0, 5});

        reserve(List.of(new Line(productId, null, 2), new Line(productId, null, 3)), null);

        assertThat(db.products.get(productId)[1]).isZero();
        assertThat(db.lines).containsExactly(List.of(productId, "-", 5));
    }

    @Test
    void aShortProductRefusesTheWholeOrder() {
        UUID other = UUID.randomUUID();
        db.products.put(productId, new int[] {0, 1});
        db.products.put(other, new int[] {0, 9});

        assertThatThrownBy(() -> reserve(List.of(new Line(productId, null, 2), new Line(other, null, 1)), null))
                .isInstanceOfSatisfying(
                        StockUnavailableException.class,
                        e -> assertThat(e.missing()).containsExactly(new Line(productId, null, 2)));
        assertThat(db.lines).isEmpty();
    }

    @Test
    void aShortVariantIsReportedByItsOwnLine() {
        db.products.put(productId, new int[] {10, 6});
        db.variants.put(variantId, 1);

        assertThatThrownBy(() -> reserve(List.of(new Line(productId, variantId, 2)), null))
                .isInstanceOfSatisfying(
                        StockUnavailableException.class,
                        e -> assertThat(e.missing()).containsExactly(new Line(productId, variantId, 2)));
    }

    @Test
    void anUnknownProductIsMissing() {
        assertThatThrownBy(() -> reserve(List.of(new Line(productId, null, 1)), null))
                .isInstanceOf(StockUnavailableException.class);
    }

    @Test
    void retriesRightAwayWhenTheVersionChangedUnderIt() {
        db.products.put(productId, new int[] {0, 5});
        db.versionBumpsBeforeUpdate = 2;

        reserve(List.of(new Line(productId, null, 2)), null);

        assertThat(db.products.get(productId)[1]).isEqualTo(3);
        assertThat(db.productUpdates).isEqualTo(3);
    }

    @Test
    void aStockThatKeepsChangingIsBusy() {
        db.products.put(productId, new int[] {0, 5});
        db.versionBumpsBeforeUpdate = 100;

        assertThatThrownBy(() -> reserve(List.of(new Line(productId, null, 2)), null))
                .isInstanceOf(StockBusyException.class);
        assertThat(db.productUpdates).isEqualTo(CatalogStockReservations.MAX_CONFLICTS);
    }

    @Test
    void aStockSoldDuringARetryIsReportedMissing() {
        db.products.put(productId, new int[] {0, 5});
        db.versionBumpsBeforeUpdate = 1;
        db.stockLostOnBump = 4;

        assertThatThrownBy(() -> reserve(List.of(new Line(productId, null, 2)), null))
                .isInstanceOf(StockUnavailableException.class);
    }

    @Test
    void productsAreTakenInAFixedOrderWhateverTheOrderOfTheLines() {
        UUID a = new UUID(1, 0);
        UUID b = new UUID(2, 0);
        db.products.put(a, new int[] {0, 5});
        db.products.put(b, new int[] {0, 5});

        reserve(List.of(new Line(b, null, 1), new Line(a, null, 1)), null);

        assertThat(db.productOrder).containsExactly(a, b);
    }

    @Test
    void reservingTwiceForTheSameOrderTakesTheStockOnce() {
        db.products.put(productId, new int[] {0, 5});

        reserve(List.of(new Line(productId, null, 2)), null);
        reserve(List.of(new Line(productId, null, 2)), null);

        assertThat(db.products.get(productId)[1]).isEqualTo(3);
    }

    @Test
    void releasingGivesTheStockBackOnlyOnce() {
        db.products.put(productId, new int[] {1, 3});
        db.variants.put(variantId, 4);
        reserve(List.of(new Line(productId, variantId, 3)), null);

        ShopContext.run(shopId, () -> reservations.release(orderId));
        ShopContext.run(shopId, () -> reservations.release(orderId));

        assertThat(db.products.get(productId)[1]).isEqualTo(3);
        assertThat(db.variants.get(variantId)).isEqualTo(4);
        assertThat(db.reservations.get(orderId)).isEqualTo("RELEASED");
    }

    @Test
    void aConsumedReservationCannotBeReleased() {
        db.products.put(productId, new int[] {0, 5});
        reserve(List.of(new Line(productId, null, 2)), null);

        ShopContext.run(shopId, () -> reservations.consume(orderId));
        ShopContext.run(shopId, () -> reservations.release(orderId));

        assertThat(db.reservations.get(orderId)).isEqualTo("CONSUMED");
        assertThat(db.products.get(productId)[1]).isEqualTo(3);
    }

    @Test
    void anOrderWithoutReservationIsIgnored() {
        ShopContext.run(shopId, () -> reservations.release(UUID.randomUUID()));
        ShopContext.run(shopId, () -> reservations.consume(UUID.randomUUID()));
    }

    @Test
    void anExpiredReservationGivesTheStockBackAndAnnouncesIt() {
        db.products.put(productId, new int[] {0, 5});
        reserve(List.of(new Line(productId, null, 2)), Duration.ofMinutes(15));
        db.due = true;

        boolean expired = ShopContext.run(shopId, () -> reservations.expire(orderId, NOW.plusSeconds(16 * 60)));

        assertThat(expired).isTrue();
        assertThat(db.reservations.get(orderId)).isEqualTo("EXPIRED");
        assertThat(db.products.get(productId)[1]).isEqualTo(5);
        verify(events).publishEvent(new StockReservationExpired(shopId, orderId));
    }

    @Test
    void aReservationNotDueOrTakenByAnotherInstanceIsLeftAlone() {
        db.products.put(productId, new int[] {0, 5});
        reserve(List.of(new Line(productId, null, 2)), Duration.ofMinutes(15));
        db.due = false;

        boolean expired = ShopContext.run(shopId, () -> reservations.expire(orderId, NOW));

        assertThat(expired).isFalse();
        assertThat(db.products.get(productId)[1]).isEqualTo(3);
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void theHoldIsTheConfiguredOne() {
        assertThat(reservations.onlinePaymentHold()).isEqualTo(Duration.ofMinutes(15));
    }

    private void reserve(List<Line> lines, Duration hold) {
        ShopContext.run(shopId, () -> reservations.reserve(orderId, lines, hold));
    }

    /** Une base en mémoire qui répond aux requêtes SQL du service, repérées par leur texte. */
    private static final class Database implements org.mockito.stubbing.Answer<Object> {
        /** produit → {version, stock disponible} */
        final Map<UUID, int[]> products = new HashMap<>();

        final Map<UUID, Integer> variants = new HashMap<>();
        final Map<UUID, String> reservations = new LinkedHashMap<>();
        final List<List<Object>> lines = new ArrayList<>();
        final List<UUID> productOrder = new ArrayList<>();
        Timestamp expiresAt;
        boolean due;
        int productUpdates;
        /** Nombre de fois où quelqu'un d'autre modifie le produit entre notre lecture et notre écriture. */
        int versionBumpsBeforeUpdate;

        int stockLostOnBump;

        @Override
        public Object answer(org.mockito.invocation.InvocationOnMock call) {
            String method = call.getMethod().getName();
            Object[] args = call.getArguments();
            String sql = args.length > 0 && args[0] instanceof String s ? s.replaceAll("\\s+", " ") : "";
            if (method.equals("batchUpdate")) {
                @SuppressWarnings("unchecked")
                List<Object[]> rows = (List<Object[]>) args[1];
                for (Object[] row : rows) {
                    lines.add(List.of(row[2], row[3] == null ? "-" : row[3], row[4]));
                }
                return new int[rows.size()];
            }
            if (method.equals("update")) {
                return update(sql, args);
            }
            if (method.equals("queryForList")) {
                return query(sql, args);
            }
            return null;
        }

        private int update(String sql, Object[] a) {
            if (sql.startsWith("insert into catalog.stock_reservations")) {
                if (reservations.containsKey((UUID) a[2])) {
                    return 0;
                }
                reservations.put((UUID) a[2], "ACTIVE");
                expiresAt = (Timestamp) a[3];
                return 1;
            }
            if (sql.startsWith("update catalog.stock_reservations set status")) {
                UUID order = (UUID) a[3];
                if (!"ACTIVE".equals(reservations.get(order))) {
                    return 0;
                }
                reservations.put(order, (String) a[1]);
                return 1;
            }
            if (sql.contains("catalog.products set stock_quantity = stock_quantity - ?")) {
                UUID id = (UUID) a[3];
                productUpdates++;
                int[] p = products.get(id);
                if (versionBumpsBeforeUpdate > 0) {
                    versionBumpsBeforeUpdate--;
                    p[0]++;
                    p[1] -= stockLostOnBump;
                    stockLostOnBump = 0;
                }
                int quantity = (Integer) a[1];
                if (((Number) a[4]).longValue() != p[0] || p[1] < quantity) {
                    return 0;
                }
                p[1] -= quantity;
                p[0]++;
                productOrder.add(id);
                return 1;
            }
            if (sql.contains("catalog.products set stock_quantity = stock_quantity + ?")) {
                int[] p = products.get((UUID) a[3]);
                p[1] += (Integer) a[1];
                p[0]++;
                return 1;
            }
            if (sql.contains("product_variants set stock_quantity = stock_quantity - ?")) {
                UUID id = (UUID) a[3];
                int quantity = (Integer) a[1];
                if (variants.get(id) < quantity) {
                    return 0;
                }
                variants.merge(id, -quantity, Integer::sum);
                return 1;
            }
            if (sql.contains("product_variants set stock_quantity = stock_quantity + ?")) {
                variants.merge((UUID) a[3], (Integer) a[1], Integer::sum);
                return 1;
            }
            throw new IllegalStateException("Requête inattendue : " + sql);
        }

        private List<Map<String, Object>> query(String sql, Object[] a) {
            if (sql.startsWith("select version, stock_quantity")) {
                int[] p = products.get((UUID) a[2]);
                if (p == null) {
                    return List.of();
                }
                return List.of(Map.of("version", (long) p[0], "stock_quantity", p[1]));
            }
            if (sql.startsWith("select product_id, variant_id, quantity")) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (List<Object> line : lines) {
                    Map<String, Object> row = new HashMap<>();
                    row.put("product_id", line.get(0));
                    row.put("variant_id", "-".equals(line.get(1)) ? null : line.get(1));
                    row.put("quantity", line.get(2));
                    rows.add(row);
                }
                return rows;
            }
            if (sql.startsWith("select order_id from catalog.stock_reservations")) {
                return due && "ACTIVE".equals(reservations.get((UUID) a[2]))
                        ? List.of(Map.of("order_id", a[2]))
                        : List.of();
            }
            throw new IllegalStateException("Requête inattendue : " + sql);
        }
    }
}
