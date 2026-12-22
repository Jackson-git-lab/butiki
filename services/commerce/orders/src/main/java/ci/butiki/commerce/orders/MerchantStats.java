package ci.butiki.commerce.orders;

import ci.butiki.commerce.catalog.LowStockAlerts;
import ci.butiki.commerce.orders.StatsQueries.StatusRow;
import ci.butiki.commerce.orders.StatsResponse.PaymentRates;
import ci.butiki.commerce.orders.StatsResponse.SalesPoint;
import ci.butiki.commerce.orders.StatsResponse.SalesTotals;
import ci.butiki.commerce.orders.StatsResponse.StatusShare;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Statistiques de la boutique courante, calculées en base par des requêtes agrégées et gardées brièvement dans
 * Valkey (voir {@link StatsCache}).
 */
@Service
public class MerchantStats {

    private static final long BASIS_POINTS = 10_000;

    private final StatsQueries queries;
    private final StatsCache cache;
    private final LowStockAlerts stockAlerts;
    private final ShopCountries countries;
    private final StatsProperties properties;
    private final Clock clock;

    MerchantStats(
            StatsQueries queries,
            StatsCache cache,
            LowStockAlerts stockAlerts,
            ShopCountries countries,
            StatsProperties properties,
            Clock clock) {
        this.queries = queries;
        this.cache = cache;
        this.stockAlerts = stockAlerts;
        this.countries = countries;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param days 7, 30 ou 90 derniers jours ; sans période du tout, 30
     * @param from premier jour d'une période personnalisée (avec {@code to})
     * @param to dernier jour d'une période personnalisée
     * @param granularity découpage de la courbe ; par défaut selon la durée
     * @throws StatsRejectedException période incohérente, dans le futur ou de plus de 366 jours
     */
    @Transactional(readOnly = true)
    public StatsResponse get(Integer days, LocalDate from, LocalDate to, StatsPeriod.Granularity granularity) {
        UUID shopId = ShopContext.require();
        Country country = countries.of(shopId);
        ZoneId zone = country.timeZone();
        StatsPeriod period;
        try {
            period = StatsPeriod.of(days, from, to, granularity, LocalDate.now(clock.withZone(zone)));
        } catch (IllegalArgumentException invalid) {
            throw new StatsRejectedException(invalid.getMessage());
        }
        return cache.get(shopId, period).orElseGet(() -> {
            StatsResponse computed = compute(shopId, country, period);
            cache.put(shopId, period, computed);
            return computed;
        });
    }

    private StatsResponse compute(UUID shopId, Country country, StatsPeriod period) {
        ZoneId zone = country.timeZone();
        StatsPeriod previous = period.previous();
        var start = period.start(zone);
        var end = period.end(zone);

        SalesTotals totals = queries.totals(shopId, start, end);
        SalesTotals previousTotals = queries.totals(shopId, previous.start(zone), previous.end(zone));
        var lowStock = stockAlerts.lowStock(properties.lowStockItems());
        List<StatusRow> statuses = queries.statuses(shopId, start, end);
        return new StatsResponse(
                country.currency().getCurrencyCode(),
                zone.getId(),
                clock.instant(),
                period.from(),
                period.to(),
                period.granularity().name(),
                totals,
                previousTotals,
                previous.from(),
                previous.to(),
                change(totals.revenue(), previousTotals.revenue()),
                change(totals.orderCount(), previousTotals.orderCount()),
                fill(period, queries.series(shopId, start, end, zone, period.granularity())),
                byStatus(statuses),
                onlinePayments(statuses),
                queries.topProducts(shopId, start, end, properties.topProducts()),
                new DashboardResponse.LowStock(
                        lowStock.total(),
                        lowStock.items().stream()
                                .map(i -> new DashboardResponse.LowStockProduct(
                                        i.productId(), i.name(), i.stockQuantity(), i.threshold()))
                                .toList()));
    }

    /** Évolution en points de base ; sans point de comparaison, elle n'existe pas (pas de « +∞ % »). */
    static Long change(long current, long previous) {
        return previous == 0 ? null : (current - previous) * BASIS_POINTS / previous;
    }

    /** Un point par jour, semaine ou mois de la période, à zéro quand rien n'a été vendu. */
    static List<SalesPoint> fill(StatsPeriod period, List<SalesPoint> found) {
        Map<LocalDate, SalesPoint> byStart =
                found.stream().collect(Collectors.toMap(SalesPoint::start, Function.identity()));
        return period.buckets().stream()
                .map(day -> byStart.getOrDefault(day, new SalesPoint(day, 0, 0)))
                .toList();
    }

    static List<StatusShare> byStatus(List<StatusRow> rows) {
        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        rows.forEach(r -> counts.merge(r.status(), r.count(), Long::sum));
        return java.util.Arrays.stream(OrderStatus.values())
                .map(s -> new StatusShare(s, counts.getOrDefault(s, 0L)))
                .toList();
    }

    /**
     * Commandes à payer en ligne : payées (même remboursées ensuite, l'argent a été encaissé), abandonnées (annulées
     * : en ligne, seule une commande non payée s'annule) et en attente.
     */
    static PaymentRates onlinePayments(List<StatusRow> rows) {
        long paid = 0;
        long abandoned = 0;
        long pending = 0;
        for (StatusRow row : rows) {
            if (row.onDelivery()) {
                continue;
            }
            switch (row.status()) {
                case PENDING_PAYMENT -> pending += row.count();
                case CANCELLED -> abandoned += row.count();
                default -> paid += row.count();
            }
        }
        Long rate = paid + abandoned == 0 ? null : paid * BASIS_POINTS / (paid + abandoned);
        return new PaymentRates(paid, abandoned, pending, rate);
    }
}
