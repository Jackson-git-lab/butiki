package ci.butiki.commerce.orders;

import ci.butiki.commerce.catalog.StockReservationExpired;
import java.util.NoSuchElementException;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Annule la commande dont la réservation de stock vient d'expirer sans paiement. L'événement est synchrone : on
 * est dans la transaction de l'expiration, le stock déjà rendu et la boutique courante posée.
 */
@Component
class ExpiredReservationCancellation {

    private final Orders orders;

    ExpiredReservationCancellation(Orders orders) {
        this.orders = orders;
    }

    @EventListener
    void on(StockReservationExpired expired) {
        try {
            Order order = orders.get(expired.orderId());
            if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
                orders.cancel(expired.orderId(), CancellationReason.PAYMENT_EXPIRED, Actor.SYSTEM);
            }
        } catch (NoSuchElementException e) {
            // Commande disparue : il ne reste que le stock, déjà rendu.
        }
    }
}
