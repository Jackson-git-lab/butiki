package ci.butiki.commerce.orders;

import java.util.UUID;

/**
 * Paiement confirmé par Paiements.
 *
 * @param amount prix de la commande, en unités mineures de {@code currency}
 * @param late paiement constaté après la fin de la réservation du stock
 */
record ConfirmedPayment(UUID paymentId, UUID orderId, long amount, String currency, boolean late) {}
