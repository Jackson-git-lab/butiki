package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.ShopContext;
import ci.butiki.commerce.tenancy.ShopDirectory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Les commandes et les fiches clients d'une personne, dans toutes les boutiques.
 *
 * <p>Un contact saisi à la commande n'est pas vérifié : le lien entre un compte et une fiche ne prouve rien. On prend
 * les commandes passées par le compte, et une fiche entière seulement si son téléphone ou son e-mail est celui,
 * vérifié, du compte. Une commande trouvée par son seul numéro sort sans nom ni adresse : le numéro a pu changer de
 * main.
 *
 * <p>La recherche traverse les boutiques : seule cette classe nomme le sujet à PostgreSQL, dans une transaction en
 * lecture seule qui ne rend que des identifiants. Les données se lisent ensuite boutique par boutique.
 */
@Service
public class SubjectData {

    /** Fiche complète, avec les adresses de livraison. */
    @Schema(name = "ExportedCustomerFile")
    public record CustomerFile(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID shopId,

            String shopName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            CustomerResponse customer,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<CustomerAddressResponse> addresses) {}

    /** @param detailsOmitted vrai quand la commande sort sans nom ni adresse */
    @Schema(name = "ExportedOrder")
    public record SubjectOrder(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID shopId,

            String shopName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean detailsOmitted,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            PlacedOrderResponse order) {}

    /** Le numéro vérifié de la personne, refusé par une boutique. */
    @Schema(name = "ExportedBlockedPhone")
    public record BlockedNumber(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID shopId,

            String shopName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String phone,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant blockedAt) {}

    public record Found(
            List<CustomerFile> customerFiles, List<SubjectOrder> orders, List<BlockedNumber> blockedPhones) {}

    private record Ref(UUID shopId, UUID id) {}

    /** Commandes et fiches trouvées dans une boutique : des identifiants seulement. */
    static final class Matches {
        final Set<UUID> orders = new LinkedHashSet<>();
        final Set<UUID> customers = new LinkedHashSet<>();
        boolean blocked;
    }

    private final JdbcTemplate jdbc;
    private final OrderRepository orders;
    private final ShopCustomerRepository customers;
    private final CustomerAddressRepository addresses;
    private final ShopDirectory shops;
    private final BlockedPhones blockedPhones;
    private final TransactionTemplate readOnly;

    SubjectData(
            JdbcTemplate jdbc,
            OrderRepository orders,
            ShopCustomerRepository customers,
            CustomerAddressRepository addresses,
            ShopDirectory shops,
            BlockedPhones blockedPhones,
            PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.orders = orders;
        this.customers = customers;
        this.addresses = addresses;
        this.shops = shops;
        this.blockedPhones = blockedPhones;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
    }

    /**
     * @param accountId compte connecté
     * @param phone son téléphone, seulement s'il est vérifié ; {@code null} sinon
     * @param email son e-mail, seulement s'il est vérifié ; {@code null} sinon
     */
    public Found of(UUID accountId, String phone, String email) {
        Objects.requireNonNull(accountId, "accountId");
        var files = new ArrayList<CustomerFile>();
        var found = new ArrayList<SubjectOrder>();
        var blocked = new ArrayList<BlockedNumber>();
        discover(accountId, phone, email)
                .forEach((shopId, matches) -> ShopContext.run(shopId, () -> {
                    readOnly.executeWithoutResult(tx -> {
                        read(shopId, accountId, matches, files, found);
                        if (matches.blocked) {
                            blockedPhones
                                    .find(phone)
                                    .ifPresent(block -> blocked.add(new BlockedNumber(
                                            shopId, shops.nameOf(shopId).orElse(null), phone, block.getCreatedAt())));
                        }
                    });
                }));
        found.sort(
                Comparator.comparing((SubjectOrder o) -> o.order().createdAt()).reversed());
        return new Found(files, found, blocked);
    }

    /** Par boutique ; utilisé aussi par l'effacement du compte ({@link SubjectErasure}). */
    Map<UUID, Matches> discover(UUID accountId, String phone, String email) {
        var byShop = new LinkedHashMap<UUID, Matches>();
        readOnly.executeWithoutResult(tx -> {
            jdbc.queryForList(
                    "select set_config('app.subject_account', ?, true), set_config('app.subject_phone', ?, true),"
                            + " set_config('app.subject_email', ?, true)",
                    accountId.toString(),
                    Objects.toString(phone, ""),
                    Objects.toString(email, ""));
            refs(
                            "select shop_id, id from orders.orders where customer_account_id = ?"
                                    + " or (customer_phone = ? and customer_phone <> '" + ErasedCustomer.PHONE + "')",
                            accountId,
                            phone)
                    .forEach(r -> byShop.computeIfAbsent(r.shopId(), s -> new Matches())
                            .orders
                            .add(r.id()));
            refs("select shop_id, id from orders.shop_customers where phone = ? or email = ?", phone, email)
                    .forEach(r -> byShop.computeIfAbsent(r.shopId(), s -> new Matches())
                            .customers
                            .add(r.id()));
            refs("select shop_id, id from orders.blocked_phones where phone = ?", phone)
                    .forEach(r -> byShop.computeIfAbsent(r.shopId(), s -> new Matches()).blocked = true);
        });
        return byShop;
    }

    private List<Ref> refs(String sql, Object... args) {
        return jdbc.query(
                sql, (rs, row) -> new Ref(rs.getObject("shop_id", UUID.class), rs.getObject("id", UUID.class)), args);
    }

    private void read(
            UUID shopId, UUID accountId, Matches matches, List<CustomerFile> files, List<SubjectOrder> found) {
        String shopName = shops.nameOf(shopId).orElse(null);
        for (UUID customerId : matches.customers) {
            customers
                    .findById(new ShopCustomerKey(shopId, customerId))
                    .ifPresent(customer -> files.add(new CustomerFile(
                            shopId,
                            shopName,
                            CustomerResponse.of(customer),
                            addresses.findByShopCustomerIdOrderByLastUsedAtDesc(customerId).stream()
                                    .map(CustomerAddressResponse::of)
                                    .toList())));
        }
        var all = new LinkedHashMap<UUID, Order>();
        if (!matches.orders.isEmpty()) {
            orders.findByIdIn(matches.orders).forEach(o -> all.put(o.getId(), o));
        }
        if (!matches.customers.isEmpty()) {
            orders.findByShopCustomerIdIn(matches.customers).forEach(o -> all.put(o.getId(), o));
        }
        for (Order order : all.values()) {
            UUID buyer = order.getCustomer().accountId();
            // La commande d'un autre compte reste la sienne, même rattachée à la fiche du sujet.
            boolean whole =
                    accountId.equals(buyer) || (buyer == null && matches.customers.contains(order.getShopCustomerId()));
            PlacedOrderResponse response = PlacedOrderResponse.of(order, null, null);
            found.add(new SubjectOrder(shopId, shopName, !whole, whole ? response : response.withoutIdentity()));
        }
    }
}
