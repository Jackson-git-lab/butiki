package ci.butiki.commerce.orders;

import java.util.List;
import java.util.UUID;

/**
 * Le panier recalculé avec les prix et le stock du moment : le navigateur n'affiche jamais un total qu'il a
 * calculé lui-même.
 *
 * @param ready toutes les lignes sont {@link LineStatus#OK} : on peut passer commande
 */
public record PricedCart(
        UUID cartId, List<PricedLine> lines, long totalAmount, String currency, int itemCount, boolean ready) {

    /**
     * @param available quantité encore disponible, seulement si elle ne suffit pas
     * @param previousPriceAmount prix vu par le client, seulement s'il a changé
     */
    public record PricedLine(
            UUID productId,
            UUID variantId,
            String name,
            String variantLabel,
            String imageUrl,
            long unitPriceAmount,
            int quantity,
            long totalAmount,
            LineStatus status,
            Integer available,
            Long previousPriceAmount) {}

    public enum LineStatus {
        OK,
        /** Prix changé depuis l'ajout au panier : le client doit le voir avant de payer. */
        PRICE_CHANGED,
        /** Plus assez de stock pour la quantité demandée. */
        INSUFFICIENT_STOCK,
        /** Produit ou déclinaison retiré de la vente. */
        UNAVAILABLE
    }
}
