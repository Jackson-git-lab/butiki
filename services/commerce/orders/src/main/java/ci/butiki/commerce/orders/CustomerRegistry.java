package ci.butiki.commerce.orders;

import ci.butiki.commerce.tenancy.Ids;
import ci.butiki.commerce.tenancy.ShopContext;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fiche client tenue à jour par les commandes : le client est retrouvé (ou créé) à chaque commande, sans doublon.
 *
 * <p>Ordre de recherche : le compte connecté d'abord (lien déjà posé), puis le téléphone, puis l'e-mail. Le client
 * trouvé est complété, jamais écrasé. Un client effacé n'a plus de contact : le même numéro qui commande de nouveau
 * ouvre une nouvelle fiche, vide de son passé.
 */
@Component
class CustomerRegistry {

    private final ShopCustomerRepository customers;

    CustomerRegistry(ShopCustomerRepository customers) {
        this.customers = customers;
    }

    /**
     * Rapproche l'acheteur d'une fiche de la boutique courante.
     *
     * @param email adresse déjà normalisée, ou null
     * @param smsConsent consentement aux SMS promotionnels donné à cette commande ; faux ne retire rien
     * @param smsConsentVersion version du libellé vue par le client, gardée avec le consentement ; peut être null
     * @return l'identifiant de la fiche
     */
    @Transactional
    UUID reconcile(
            Customer buyer, String email, String currency, boolean smsConsent, String smsConsentVersion, Instant now) {
        UUID shopId = ShopContext.require();
        UUID id = find(shopId, buyer, email).orElseGet(() -> create(shopId, buyer, currency));
        customers.fillContact(shopId, id, blankToNull(buyer.name()), buyer.phone(), email);
        if (smsConsent) {
            customers.grantSmsConsent(shopId, id, now, smsConsentVersion);
        }
        if (buyer.accountId() != null) {
            customers.linkAccount(shopId, buyer.accountId(), id);
        }
        return id;
    }

    /** Retient l'adresse à domicile de la commande pour la proposer à la suivante. */
    @Transactional
    void rememberAddress(UUID customerId, DeliveryAddress address) {
        if (address == null || address.getMethod() != DeliveryQuote.Method.HOME) {
            return;
        }
        String landmark =
                address.getLandmark() == null ? "" : address.getLandmark().strip();
        customers.rememberAddress(
                ShopContext.require(),
                Ids.next(),
                customerId,
                address.getArea().strip(),
                address.getDistrict().strip(),
                landmark);
    }

    /** Recalcule les compteurs du client de la commande, s'il en a un ; à appeler une fois la commande écrite. */
    @Transactional
    void refreshStats(Order order) {
        if (order.getShopCustomerId() != null) {
            customers.refreshStats(order.getShopId(), order.getShopCustomerId());
        }
    }

    private Optional<UUID> find(UUID shopId, Customer buyer, String email) {
        if (buyer.accountId() != null) {
            Optional<UUID> linked = customers.findIdByAccount(shopId, buyer.accountId());
            if (linked.isPresent()) {
                return linked;
            }
        }
        Optional<UUID> byPhone = customers.findIdByPhone(shopId, buyer.phone());
        if (byPhone.isPresent() || email == null) {
            return byPhone;
        }
        return customers.findIdByEmail(shopId, email);
    }

    private UUID create(UUID shopId, Customer buyer, String currency) {
        return customers
                .insertByPhone(shopId, Ids.next(), buyer.phone(), blankToNull(buyer.name()), currency)
                .getFirst();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
