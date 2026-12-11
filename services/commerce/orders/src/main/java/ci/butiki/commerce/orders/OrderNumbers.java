package ci.butiki.commerce.orders;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Numéros de commande lisibles, qui se suivent dans chaque boutique (1001, 1002…). Un seul ordre SQL incrémente et
 * lit le compteur : deux commandes simultanées ne reçoivent jamais le même numéro, la seconde attend la fin de la
 * transaction de la première. À appeler dans la transaction qui crée la commande : si elle échoue, le numéro n'est
 * pas consommé.
 */
@Component
class OrderNumbers {

    static final long FIRST = 1001;

    @PersistenceContext
    private EntityManager entities;

    String next(UUID shopId) {
        Number value = (Number) entities.createNativeQuery("""
                        INSERT INTO orders.order_number_counters (shop_id, last_value)
                        VALUES (:shopId, :first)
                        ON CONFLICT (shop_id) DO UPDATE SET last_value = order_number_counters.last_value + 1
                        RETURNING last_value
                        """)
                .setParameter("shopId", shopId)
                .setParameter("first", FIRST)
                .getSingleResult();
        return Long.toString(value.longValue());
    }
}
