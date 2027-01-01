package ci.butiki.commerce.orders;

import ci.butiki.commerce.orders.CustomerRejectedException.Reason;
import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Les clients de la boutique courante, côté commerçant : liste, fiche, correction, retrait des consentements, export
 * et effacement.
 *
 * <p>L'effacement garde les commandes (comptabilité) mais en retire l'identité : voir {@link #erase}.
 */
@Service
public class MerchantCustomers {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int FICHE_ORDERS = 50;
    private static final int NAME_MAX_LENGTH = 120;

    static final String CUSTOMER_ERASED = "commerce.customer.erased";
    /** Commandes annoncées par événement, au plus. */
    static final int ERASED_ORDERS_PER_EVENT = 500;

    private final ShopCustomerRepository customers;
    private final CustomerAddressRepository addresses;
    private final OrderRepository orders;
    private final OrderEventRepository outbox;
    private final BlockedPhones blockedPhones;
    private final Clock clock;

    MerchantCustomers(
            ShopCustomerRepository customers,
            CustomerAddressRepository addresses,
            OrderRepository orders,
            OrderEventRepository outbox,
            BlockedPhones blockedPhones,
            Clock clock) {
        this.customers = customers;
        this.addresses = addresses;
        this.orders = orders;
        this.outbox = outbox;
        this.blockedPhones = blockedPhones;
        this.clock = clock;
    }

    /** Clients actifs dont le nom, le téléphone ou l'e-mail contient {@code query} ; sans recherche, tous. */
    @Transactional(readOnly = true)
    public CustomerPage list(String query, int page, int size) {
        CustomerSearch search = CustomerSearch.of(query);
        Page<ShopCustomer> found = customers.search(
                search.pattern(),
                search.phonePattern(),
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE)));
        return new CustomerPage(
                found.getContent().stream().map(CustomerResponse::of).toList(),
                found.getNumber(),
                found.getSize(),
                found.getTotalElements(),
                found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public CustomerDetail get(UUID id) {
        ShopCustomer customer = find(id);
        List<OrderSummary> recent = orders.findByShopCustomerIdOrderByCreatedAtDescIdDesc(
                        id, PageRequest.of(0, FICHE_ORDERS))
                .map(OrderSummary::of)
                .getContent();
        return new CustomerDetail(CustomerResponse.of(customer), addressesOf(id), recent);
    }

    /** Remplace le nom et l'e-mail ; un client effacé ne se modifie plus. */
    @Transactional
    public CustomerResponse update(UUID id, CustomerRequest request) {
        ShopCustomer customer = find(id);
        if (customer.isErased()) {
            throw new CustomerRejectedException(Reason.ERASED);
        }
        List<String> invalid = new ArrayList<>();
        String name = request.name() == null || request.name().isBlank()
                ? null
                : request.name().strip();
        if (name != null && name.length() > NAME_MAX_LENGTH) {
            invalid.add("name");
        }
        String email = null;
        if (request.email() != null && !request.email().isBlank()) {
            email = CustomerEmails.normalize(request.email()).orElse(null);
            if (email == null) {
                invalid.add("email");
            }
        }
        if (email == null && customer.getPhone() == null && !invalid.contains("email")) {
            invalid.add("email");
        }
        if (!invalid.isEmpty()) {
            throw new CustomerRejectedException(Reason.INVALID, invalid);
        }
        if (email != null
                && !email.equals(customer.getEmail())
                && customers.findIdByEmail(customer.getShopId(), email).isPresent()) {
            throw new CustomerRejectedException(Reason.EMAIL_TAKEN);
        }
        customer.rename(name, email);
        try {
            return CustomerResponse.of(customers.saveAndFlush(customer));
        } catch (DataIntegrityViolationException e) {
            // Un autre client vient de prendre cette adresse : l'index d'unicité tranche.
            throw new CustomerRejectedException(Reason.EMAIL_TAKEN);
        }
    }

    /** Retire les consentements demandés ; en donner un est refusé, c'est au client de le faire. */
    @Transactional
    public CustomerResponse revokeConsents(UUID id, ConsentRevocationRequest request) {
        List<String> invalid = new ArrayList<>();
        if (Boolean.TRUE.equals(request.sms())) {
            invalid.add("sms");
        }
        if (Boolean.TRUE.equals(request.email())) {
            invalid.add("email");
        }
        if (request.sms() == null && request.email() == null) {
            invalid.add("body");
        }
        if (!invalid.isEmpty()) {
            throw new CustomerRejectedException(Reason.INVALID, invalid);
        }
        ShopCustomer customer = find(id);
        customer.revokeConsents(
                Boolean.FALSE.equals(request.sms()), Boolean.FALSE.equals(request.email()), clock.instant());
        return CustomerResponse.of(customers.saveAndFlush(customer));
    }

    /** Tout ce que la boutique garde sur le client : fiche, adresses et commandes complètes. */
    @Transactional(readOnly = true)
    public CustomerExport export(UUID id) {
        ShopCustomer customer = find(id);
        List<PlacedOrderResponse> all = new ArrayList<>();
        int page = 0;
        Page<Order> found;
        do {
            found = orders.findByShopCustomerIdOrderByCreatedAtDescIdDesc(id, PageRequest.of(page++, MAX_PAGE_SIZE));
            found.forEach(order -> all.add(PlacedOrderResponse.of(order, null, null)));
        } while (found.hasNext());
        if (customer.getPhone() != null) {
            orders.findByShopCustomerIdIsNullAndCustomerPhone(customer.getPhone())
                    .forEach(order -> all.add(PlacedOrderResponse.of(order, null, null)));
            all.sort(Comparator.comparing(PlacedOrderResponse::createdAt).reversed());
        }
        return new CustomerExport(
                clock.instant(),
                CustomerResponse.of(customer),
                addressesOf(id),
                all,
                blockedPhones.blockedAt(customer.getPhone()));
    }

    /**
     * Efface le client à sa demande : son identité disparaît de la fiche (nom, téléphone, e-mail, consentements,
     * lien avec son compte, adresses, blocage de son numéro) et des commandes, que la comptabilité garde avec leurs montants. Un journal
     * sans donnée personnelle en garde la trace. Les liens de suivi sont supprimés, et les autres services sont
     * prévenus par {@code commerce.customer.erased}, qui ne porte que des identifiants. Idempotent : un client déjà
     * effacé rend le même résultat.
     *
     * @throws CustomerRejectedException une commande du client n'est pas terminée : rien n'est effacé
     */
    @Transactional
    public CustomerErasureResponse erase(UUID id) {
        customers.lock(ShopContext.require(), id);
        ShopCustomer customer = find(id);
        UUID shopId = customer.getShopId();
        if (customer.isErased()) {
            return new CustomerErasureResponse(id, customer.getErasedAt(), customers.countOrders(shopId, id), 0);
        }
        // Avant la vérification : une ancienne commande non terminée retient aussi l'effacement.
        int attached = customer.getPhone() == null ? 0 : customers.attachEarlierOrders(shopId, id, customer.getPhone());
        if (orders.existsByShopCustomerIdAndStatusIn(id, OrderStatus.IN_PROGRESS)) {
            throw new CustomerRejectedException(Reason.ORDERS_IN_PROGRESS);
        }
        Instant now = clock.instant();
        List<UUID> orderIds = customers.findOrderIds(shopId, id);
        customers.deleteTrackingTokens(shopId, id);
        int ordersKept = customers.anonymizeOrders(shopId, id, ErasedCustomer.PHONE);
        customers.anonymizeRedemptions(shopId, id, ErasedCustomer.PHONE);
        int addressesDeleted = customers.deleteAddresses(shopId, id);
        customers.deleteAccountLinks(shopId, id);
        blockedPhones.forget(customer.getPhone());
        customer.erase(now);
        customers.saveAndFlush(customer);
        if (attached > 0) {
            customers.refreshStats(shopId, id);
        }
        customers.logErasure(shopId, Ids.next(), id, ordersKept, addressesDeleted, now);
        announceErasure(shopId, id, orderIds, now);
        return new CustomerErasureResponse(id, now, ordersKept, addressesDeleted);
    }

    @Transactional(readOnly = true)
    public boolean hasOrdersInProgress() {
        return orders.existsByStatusIn(OrderStatus.IN_PROGRESS);
    }

    /** Au plus {@code max} fiches clients pas encore effacées. */
    @Transactional(readOnly = true)
    public List<UUID> customersToErase(int max) {
        return customers.findIdsToErase(ShopContext.require(), max);
    }

    /**
     * Retire l'identité d'au plus {@code max} commandes qui n'ont pas de fiche client, pour l'effacement d'une boutique
     * fermée.
     *
     * @return le nombre de commandes traitées ; 0 : il n'en reste pas
     */
    @Transactional
    public int eraseUnattachedOrders(int max) {
        UUID shopId = ShopContext.require();
        List<UUID> orderIds = customers.findUnattachedOrderIds(shopId, ErasedCustomer.PHONE, max);
        if (orderIds.isEmpty()) {
            return 0;
        }
        customers.deleteTrackingTokensOf(shopId, orderIds);
        customers.anonymizeRedemptionsOf(shopId, orderIds, ErasedCustomer.PHONE);
        customers.anonymizeOrdersOf(shopId, orderIds, ErasedCustomer.PHONE);
        announceErasure(shopId, null, orderIds, clock.instant());
        return orderIds.size();
    }

    /**
     * Retire l'identité d'au plus {@code max} commandes d'une personne qui supprime son compte et que la fiche client
     * n'a pas couvertes : celles de son compte, et celles sans compte passées avec son numéro vérifié. Son lien avec les
     * fiches de la boutique est supprimé.
     *
     * @param phone son téléphone vérifié, ou {@code null}
     * @return le nombre de commandes traitées ; moins que {@code max} : il n'en reste pas
     * @throws CustomerRejectedException une de ces commandes n'est pas terminée : rien n'est effacé
     */
    @Transactional
    public int eraseOrdersOf(UUID accountId, String phone, int max) {
        UUID shopId = ShopContext.require();
        List<UUID> orderIds = customers.lockOrdersOfSubject(shopId, accountId, phone, max);
        if (!orderIds.isEmpty()) {
            if (orders.existsByIdInAndStatusIn(orderIds, OrderStatus.IN_PROGRESS)) {
                throw new CustomerRejectedException(Reason.ORDERS_IN_PROGRESS);
            }
            customers.deleteTrackingTokensOf(shopId, orderIds);
            customers.anonymizeRedemptionsOf(shopId, orderIds, ErasedCustomer.PHONE);
            customers.anonymizeOrdersOf(shopId, orderIds, ErasedCustomer.PHONE);
            announceErasure(shopId, null, orderIds, clock.instant());
        }
        customers.deleteAccountLinksOf(shopId, accountId);
        return orderIds.size();
    }

    private void announceErasure(UUID shopId, UUID customerId, List<UUID> orderIds, Instant now) {
        for (int from = 0; from < orderIds.size(); from += ERASED_ORDERS_PER_EVENT) {
            List<String> batch =
                    orderIds.subList(from, Math.min(from + ERASED_ORDERS_PER_EVENT, orderIds.size())).stream()
                            .map(UUID::toString)
                            .toList();
            Map<String, Object> data = customerId == null
                    ? Map.of("orderIds", batch)
                    : Map.of("shopCustomerId", customerId.toString(), "orderIds", batch);
            outbox.save(new OrderEvent(shopId, CUSTOMER_ERASED, 1, data, now));
        }
    }

    private ShopCustomer find(UUID id) {
        return customers
                .findById(new ShopCustomerKey(ShopContext.require(), id))
                .orElseThrow(() -> new CustomerRejectedException(Reason.NOT_FOUND));
    }

    private List<CustomerAddressResponse> addressesOf(UUID id) {
        return addresses.findByShopCustomerIdOrderByLastUsedAtDesc(id).stream()
                .map(CustomerAddressResponse::of)
                .toList();
    }
}
