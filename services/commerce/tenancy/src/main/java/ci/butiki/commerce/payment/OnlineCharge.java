package ci.butiki.commerce.payment;

/**
 * Ce que paie le client en ligne, avec les taux appliqués, recopiés sur la commande.
 *
 * @param feeAmount frais ajoutés au prix
 * @param payableAmount prix et frais
 */
public record OnlineCharge(long feeAmount, long payableAmount, int collectionRateBps, int payoutRateBps) {}
