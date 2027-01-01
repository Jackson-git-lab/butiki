package ci.butiki.notifications.contact;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Contact du client de chaque commande, copié de {@code commerce.order.created} : les événements de statut ne portent
 * que l'identifiant de la commande, et le téléphone ne doit pas être redemandé à Commerce à chaque message.
 */
public class OrderContacts {

    /** Numéro qui remplace celui d'un client effacé : l'indicatif +999 n'est attribué à aucun pays. */
    static final String ERASED_PHONE = "+99900000000";

    private final JdbcTemplate jdbc;

    public OrderContacts(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Enregistre le contact (une seconde fois pour la même commande : mis à jour).
     *
     * @return faux si le client de la commande a été effacé : rien n'est enregistré
     */
    public boolean save(UUID shopId, UUID orderId, Contact contact) {
        return jdbc.update(
                        """
                INSERT INTO notifications.order_contacts
                    (shop_id, order_id, phone, locale, order_number, shop_name, shop_slug, delivery_method,
                     pickup_name)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (shop_id, order_id) DO UPDATE SET phone = EXCLUDED.phone, locale = EXCLUDED.locale,
                    order_number = EXCLUDED.order_number, shop_name = EXCLUDED.shop_name,
                    shop_slug = EXCLUDED.shop_slug, delivery_method = EXCLUDED.delivery_method,
                    pickup_name = EXCLUDED.pickup_name
                WHERE order_contacts.phone <> ?
                """,
                        shopId,
                        orderId,
                        contact.phone(),
                        contact.locale(),
                        contact.orderNumber(),
                        contact.shopName(),
                        contact.shopSlug(),
                        contact.deliveryMethod(),
                        contact.pickupName(),
                        ERASED_PHONE)
                == 1;
    }

    /**
     * Retire le numéro des commandes d'un client effacé, à appeler dans une transaction. La ligne reste, sans numéro
     * réel, jusqu'à sa purge : un événement en retard ne recrée pas le contact et ne part pas en file morte. Une
     * commande encore inconnue est notée de la même façon.
     *
     * @return les numéros retirés
     */
    public Set<String> erase(UUID shopId, List<UUID> orderIds) {
        Set<String> phones = new LinkedHashSet<>();
        for (UUID orderId : orderIds) {
            // Insérer d'abord : un order.created en cours d'écriture est ainsi attendu, puis lu.
            jdbc.update("""
                    INSERT INTO notifications.order_contacts (shop_id, order_id, phone, locale)
                    VALUES (?, ?, ?, 'fr') ON CONFLICT (shop_id, order_id) DO NOTHING
                    """, shopId, orderId, ERASED_PHONE);
            find(shopId, orderId).filter(contact -> !contact.erased()).ifPresent(contact -> {
                phones.add(contact.phone());
                jdbc.update(
                        "UPDATE notifications.order_contacts SET phone = ? WHERE shop_id = ? AND order_id = ?",
                        ERASED_PHONE,
                        shopId,
                        orderId);
            });
        }
        return phones;
    }

    /**
     * Réserve le seul SMS de suivi permis en mode économe, à appeler dans la transaction qui le met en file.
     *
     * @return faux s'il a déjà été pris
     */
    public boolean claimFollowUp(UUID shopId, UUID orderId) {
        return jdbc.update("""
                        UPDATE notifications.order_contacts SET follow_up_sms_at = now()
                        WHERE shop_id = ? AND order_id = ? AND follow_up_sms_at IS NULL
                        """, shopId, orderId) == 1;
    }

    public Optional<Contact> find(UUID shopId, UUID orderId) {
        return jdbc
                .query(
                        """
                        SELECT phone, locale, order_number, shop_name, shop_slug, delivery_method, pickup_name
                        FROM notifications.order_contacts WHERE shop_id = ? AND order_id = ?
                        """,
                        (rs, row) -> new Contact(
                                rs.getString("phone"),
                                rs.getString("locale"),
                                rs.getString("order_number"),
                                rs.getString("shop_name"),
                                rs.getString("shop_slug"),
                                rs.getString("delivery_method"),
                                rs.getString("pickup_name")),
                        shopId,
                        orderId)
                .stream()
                .findFirst();
    }

    /** Tout sauf le téléphone et la langue peut manquer (contact enregistré sans ces informations). */
    public record Contact(
            String phone,
            String locale,
            String orderNumber,
            String shopName,
            String shopSlug,
            String deliveryMethod,
            String pickupName) {

        public Contact(
                String phone,
                String locale,
                String orderNumber,
                String shopName,
                String shopSlug,
                String deliveryMethod) {
            this(phone, locale, orderNumber, shopName, shopSlug, deliveryMethod, null);
        }

        /** Client effacé : il n'y a plus personne à prévenir. */
        public boolean erased() {
            return ERASED_PHONE.equals(phone);
        }
    }
}
