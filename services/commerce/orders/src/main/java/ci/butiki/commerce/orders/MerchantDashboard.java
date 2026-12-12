package ci.butiki.commerce.orders;

import ci.butiki.commerce.catalog.LowStockAlerts;
import ci.butiki.commerce.tenancy.Country;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopCountries;
import java.time.Clock;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * L'accueil du commerçant : les chiffres sont calculés en base par des requêtes agrégées (aucune commande n'est
 * chargée), sur la boutique courante.
 */
@Service
public class MerchantDashboard {

    private final OrderRepository orders;
    private final LowStockAlerts stockAlerts;
    private final ShopCountries countries;
    private final DashboardProperties properties;
    private final Clock clock;

    MerchantDashboard(
            OrderRepository orders,
            LowStockAlerts stockAlerts,
            ShopCountries countries,
            DashboardProperties properties,
            Clock clock) {
        this.orders = orders;
        this.stockAlerts = stockAlerts;
        this.countries = countries;
        this.properties = properties;
        this.clock = clock;
    }

    /** Une seule transaction : les trois lectures voient la boutique courante sous Row-Level Security. */
    @Transactional(readOnly = true)
    public DashboardResponse get() {
        Country country = countries.of(ShopContext.require());
        DashboardPeriods periods = DashboardPeriods.of(clock, country.timeZone());

        SalesFigures sales = orders.salesSince(periods.dayStart(), periods.weekStart());
        Map<OrderStatus, Long> toHandle = new EnumMap<>(OrderStatus.class);
        orders.countToHandle().forEach(c -> toHandle.put(c.status(), c.count()));
        var lowStock = stockAlerts.lowStock(properties.lowStockItems());

        long awaiting = toHandle.getOrDefault(OrderStatus.PENDING_PAYMENT, 0L);
        long paid = toHandle.getOrDefault(OrderStatus.PAID, 0L);
        long preparing = toHandle.getOrDefault(OrderStatus.PREPARING, 0L);
        return new DashboardResponse(
                country.currency().getCurrencyCode(),
                country.timeZone().getId(),
                clock.instant(),
                new DashboardResponse.Sales(periods.dayStart(), sales.todayCount(), sales.todayRevenue()),
                new DashboardResponse.Sales(periods.weekStart(), sales.weekCount(), sales.weekRevenue()),
                new DashboardResponse.ToHandle(awaiting + paid + preparing, awaiting, paid, preparing),
                new DashboardResponse.LowStock(
                        lowStock.total(),
                        lowStock.items().stream()
                                .map(i -> new DashboardResponse.LowStockProduct(
                                        i.productId(), i.name(), i.stockQuantity(), i.threshold()))
                                .toList()));
    }
}
