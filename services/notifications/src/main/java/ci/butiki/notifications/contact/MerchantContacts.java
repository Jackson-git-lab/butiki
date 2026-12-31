package ci.butiki.notifications.contact;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Contact du commerçant de chaque boutique, copié de {@code commerce.order.created} : les événements de reversement ne
 * le portent pas.
 */
public class MerchantContacts {

    private final JdbcTemplate jdbc;

    public MerchantContacts(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Remplace le contact connu de la boutique. Sans numéro ni adresse : rien n'est changé. */
    public void save(UUID shopId, Contact contact) {
        if (contact.phone() == null && contact.email() == null) {
            return;
        }
        jdbc.update("""
                INSERT INTO notifications.merchant_contacts (shop_id, phone, email, shop_country)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (shop_id) DO UPDATE SET phone = EXCLUDED.phone, email = EXCLUDED.email,
                    shop_country = EXCLUDED.shop_country
                """, shopId, contact.phone(), contact.email(), contact.shopCountry());
    }

    /** La boutique a fermé et son argent est soldé : son contact n'a plus d'usage. */
    public void delete(UUID shopId) {
        jdbc.update("DELETE FROM notifications.merchant_contacts WHERE shop_id = ?", shopId);
    }

    public Optional<Contact> find(UUID shopId) {
        return jdbc
                .query(
                        "SELECT phone, email, shop_country FROM notifications.merchant_contacts WHERE shop_id = ?",
                        (rs, row) ->
                                new Contact(rs.getString("phone"), rs.getString("email"), rs.getString("shop_country")),
                        shopId)
                .stream()
                .findFirst();
    }

    /** Chaque champ peut manquer, mais pas le numéro et l'adresse à la fois pour un contact enregistré. */
    public record Contact(String phone, String email, String shopCountry) {}
}
