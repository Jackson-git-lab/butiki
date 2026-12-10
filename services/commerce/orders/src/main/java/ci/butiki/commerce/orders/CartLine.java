package ci.butiki.commerce.orders;

import java.util.UUID;

/**
 * Une ligne du panier telle que le client l'envoie.
 *
 * @param variantId déclinaison choisie ; {@code null} pour un produit simple
 * @param seenPriceAmount prix unitaire affiché au client, pour lui signaler un changement à la validation
 */
public record CartLine(UUID productId, UUID variantId, int quantity, Long seenPriceAmount) {}
