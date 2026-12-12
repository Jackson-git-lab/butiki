package ci.butiki.commerce.catalog;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Réservation du stock pour une commande, dans la boutique courante. Chaque appel rejoint la transaction de
 * l'appelant : la réservation est enregistrée, ou annulée, avec la commande.
 *
 * <p>{@code stockQuantity} d'un produit est le stock <b>disponible</b> : il baisse à la réservation et remonte à
 * la libération.
 */
public interface StockReservations {

    /**
     * Réserve toutes les lignes ou aucune. Sans effet si la commande a déjà une réservation.
     *
     * @param hold durée de la réservation (paiement en ligne : elle expire et {@code commerce.stock.reserved} est
     *     publié) ; {@code null} pour une réservation sans expiration ni événement (paiement à la livraison)
     * @return fin de la réservation créée ; {@code null} sans expiration ou si la commande en avait déjà une
     * @throws StockUnavailableException une ligne ne peut plus être servie ; rien n'est réservé
     * @throws StockBusyException le produit est trop sollicité en ce moment
     */
    Instant reserve(UUID orderId, List<Line> lines, Duration hold);

    /** Rend le stock d'une réservation active (annulation de la commande) ; sans effet sinon. */
    void release(UUID orderId);

    /** La commande est honorée : le stock est définitivement sorti, la réservation ne peut plus être rendue. */
    void consume(UUID orderId);

    /** Durée de réservation d'une commande à payer en ligne ({@code butiki.stock.reservation-ttl}). */
    Duration onlinePaymentHold();

    record Line(UUID productId, UUID variantId, int quantity) {}
}
