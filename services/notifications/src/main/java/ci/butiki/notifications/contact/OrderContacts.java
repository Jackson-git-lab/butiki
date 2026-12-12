package ci.butiki.notifications.contact;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Contact du client de chaque commande, copié de {@code commerce.order.created} : les événements de statut ne portent
 * que l'identifiant de la commande, et le téléphone ne doit pas être redemandé à Commerce à chaque message.
 */
public class OrderContacts {

    private final JdbcTemplate jdbc;

    public OrderContacts(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Enregistre le contact (une seconde fois pour la même commande : mis à jour). */
    public void save(UUID shopId, UUID orderId, String phone, String locale) {
        jdbc.update("""
                INSERT INTO notifications.order_contacts (shop_id, order_id, phone, locale)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (shop_id, order_id) DO UPDATE SET phone = EXCLUDED.phone, locale = EXCLUDED.locale
                """, shopId, orderId, phone, locale);
    }

    public Optional<Contact> find(UUID shopId, UUID orderId) {
        return jdbc
                .query(
                        "SELECT phone, locale FROM notifications.order_contacts WHERE shop_id = ? AND order_id = ?",
                        (rs, row) -> new Contact(rs.getString("phone"), rs.getString("locale")),
                        shopId,
                        orderId)
                .stream()
                .findFirst();
    }

    public record Contact(String phone, String locale) {}
}
