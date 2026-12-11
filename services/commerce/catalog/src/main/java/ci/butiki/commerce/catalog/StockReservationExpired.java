package ci.butiki.commerce.catalog;

import java.util.UUID;

/**
 * Publié, de façon synchrone et dans sa transaction, quand une réservation expire et que son stock est rendu ;
 * les commandes s'y abonnent pour annuler la commande impayée.
 */
public record StockReservationExpired(UUID shopId, UUID orderId) {}
