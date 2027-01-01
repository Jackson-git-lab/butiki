package ci.butiki.commerce.orders;

import ci.butiki.commerce.orders.SupportOrderViews.SupportOrderChange;
import ci.butiki.commerce.orders.SupportOrderViews.SupportOrderDetail;
import ci.butiki.commerce.orders.SupportOrderViews.SupportOrderLine;
import ci.butiki.commerce.orders.SupportOrderViews.SupportOrderList;
import ci.butiki.commerce.orders.SupportOrderViews.SupportOrderSearch;
import ci.butiki.commerce.orders.SupportOrderViews.SupportOrderSummary;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Les commandes vues par l'équipe de la plateforme, en lecture seule. La recherche traverse les boutiques par la
 * politique {@code app.platform_read} ; le détail se lit dans le contexte de la boutique. Chaque recherche et chaque
 * lecture est écrite au journal, dans la même transaction.
 */
@Service
class SupportOrders {

    static final int MAX_RESULTS = 50;
    static final Duration SEARCH_WINDOW = Duration.ofDays(90);
    private static final Pattern NUMBER = Pattern.compile("\\d{1,12}");

    /** Critères vérifiés : un numéro de boutique, un téléphone complet, ou les dernières commandes d'une boutique. */
    record Criteria(UUID shopId, String number, String phone) {

        static Criteria of(SupportOrderSearch search) {
            if (search == null) {
                throw new InvalidSupportSearchException();
            }
            String number = blankToNull(search.number());
            String raw = blankToNull(search.phone());
            if (raw != null) {
                String phone = CustomerPhones.normalize(raw)
                        .filter(p -> !ErasedCustomer.isErased(p))
                        .orElseThrow(InvalidSupportSearchException::new);
                if (number != null) {
                    throw new InvalidSupportSearchException();
                }
                return new Criteria(search.shopId(), null, phone);
            }
            if (search.shopId() == null
                    || number != null && !NUMBER.matcher(number).matches()) {
                throw new InvalidSupportSearchException();
            }
            return new Criteria(search.shopId(), number, null);
        }

        private static String blankToNull(String value) {
            return value == null || value.isBlank() ? null : value.strip();
        }
    }

    private final JdbcTemplate jdbc;
    private final OrderRepository orders;
    private final ShopDirectory shops;
    private final ClientIpFingerprint fingerprint;
    private final Clock clock;
    private final TransactionTemplate transactions;

    SupportOrders(
            JdbcTemplate jdbc,
            OrderRepository orders,
            ShopDirectory shops,
            ClientIpFingerprint fingerprint,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.orders = orders;
        this.shops = shops;
        this.fingerprint = fingerprint;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    SupportOrderList search(SupportOrderSearch search, UUID actor) {
        Criteria criteria = Criteria.of(search);
        var sql = new StringBuilder(
                "select shop_id, id, number, status, payment_method, created_at, total_amount, currency,"
                        + " customer_name, customer_phone from orders.orders where created_at >= ?");
        List<Object> args = new ArrayList<>();
        args.add(Timestamp.from(clock.instant().minus(SEARCH_WINDOW)));
        if (criteria.shopId() != null) {
            sql.append(" and shop_id = ?");
            args.add(criteria.shopId());
        }
        if (criteria.number() != null) {
            sql.append(" and number = ?");
            args.add(criteria.number());
        }
        if (criteria.phone() != null) {
            // La seconde condition permet d'utiliser l'index partiel sur le téléphone.
            sql.append(" and customer_phone = ? and customer_phone <> '" + ErasedCustomer.PHONE + "'");
            args.add(criteria.phone());
        }
        sql.append(" order by created_at desc, id limit " + MAX_RESULTS);

        List<SupportOrderSummary> found = transactions.execute(tx -> {
            jdbc.queryForObject("select set_config('app.platform_read', 'on', true)", String.class);
            List<SupportOrderSummary> rows = jdbc.query(sql.toString(), (rs, row) -> summary(rs), args.toArray());
            log(actor, "SEARCH", criteria.shopId(), null, fingerprintOf(criteria));
            return rows;
        });
        // Les noms se lisent boutique par boutique, donc après la transaction de recherche.
        var names = new HashMap<UUID, String>();
        found.forEach(
                o -> names.computeIfAbsent(o.shopId(), id -> shops.nameOf(id).orElse(null)));
        return new SupportOrderList(
                found.stream().map(o -> named(o, names.get(o.shopId()))).toList());
    }

    SupportOrderDetail read(UUID shopId, UUID orderId, UUID actor) {
        String shopName = shops.nameOf(shopId).orElse(null);
        return ShopContext.run(
                shopId,
                () -> transactions.execute(tx -> {
                    Order order =
                            orders.findById(new OrderKey(shopId, orderId)).orElseThrow(NoSuchElementException::new);
                    log(actor, "VIEW", shopId, orderId, null);
                    return detail(order, shopName);
                }));
    }

    /** Indicatif et deux derniers chiffres ; {@code null} pour un client effacé. */
    static String mask(String phone) {
        if (phone == null || ErasedCustomer.isErased(phone) || phone.length() < 6) {
            return null;
        }
        try {
            int country = PhoneNumberUtil.getInstance().parse(phone, null).getCountryCode();
            return "+" + country + " •••• " + phone.substring(phone.length() - 2);
        } catch (NumberParseException e) {
            return null;
        }
    }

    private String fingerprintOf(Criteria criteria) {
        String kind = criteria.phone() != null
                ? "phone:" + criteria.phone()
                : criteria.number() != null ? "number:" + criteria.number() : "recent";
        return fingerprint.of("support-search:" + kind);
    }

    private void log(UUID actor, String action, UUID shopId, UUID orderId, String searchFingerprint) {
        jdbc.update(
                "insert into orders.support_access_log"
                        + " (id, actor_account_id, action, shop_id, order_id, search_fingerprint, created_at)"
                        + " values (?, ?, ?, ?, ?, ?, ?)",
                Ids.next(),
                actor,
                action,
                shopId,
                orderId,
                searchFingerprint,
                Timestamp.from(clock.instant()));
    }

    private static SupportOrderSummary summary(ResultSet rs) throws SQLException {
        return new SupportOrderSummary(
                rs.getObject("shop_id", UUID.class),
                null,
                rs.getObject("id", UUID.class),
                rs.getString("number"),
                OrderStatus.valueOf(rs.getString("status")),
                PaymentMethod.valueOf(rs.getString("payment_method")),
                rs.getTimestamp("created_at").toInstant(),
                rs.getLong("total_amount"),
                rs.getString("currency").strip(),
                rs.getString("customer_name"),
                mask(rs.getString("customer_phone")));
    }

    private static SupportOrderSummary named(SupportOrderSummary o, String shopName) {
        return new SupportOrderSummary(
                o.shopId(),
                shopName,
                o.id(),
                o.number(),
                o.status(),
                o.paymentMethod(),
                o.createdAt(),
                o.totalAmount(),
                o.currency(),
                o.customerName(),
                o.maskedPhone());
    }

    private static SupportOrderDetail detail(Order order, String shopName) {
        Customer customer = order.getCustomer();
        DeliveryAddress delivery = order.getDelivery();
        return new SupportOrderDetail(
                new SupportOrderSummary(
                        order.getShopId(),
                        shopName,
                        order.getId(),
                        order.getNumber(),
                        order.getStatus(),
                        order.getPaymentMethod(),
                        order.getCreatedAt(),
                        order.getTotalAmount(),
                        order.getCurrency(),
                        customer.name(),
                        mask(customer.phone())),
                delivery == null ? null : delivery.getMethod(),
                delivery == null ? null : delivery.getArea(),
                order.getLines().stream()
                        .map(l -> new SupportOrderLine(
                                l.getProductName(), l.getVariantLabel(), l.getQuantity(), l.getUnitPriceAmount()))
                        .toList(),
                order.getSubtotalAmount(),
                order.getDeliveryAmount(),
                order.getDiscountAmount(),
                order.getHistory().stream()
                        .map(c -> new SupportOrderChange(
                                c.getFromStatus(), c.getToStatus(), c.getActor(), c.getChangedAt()))
                        .toList());
    }
}
