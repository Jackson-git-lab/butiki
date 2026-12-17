package ci.butiki.commerce.payment;

/**
 * Frais du paiement en ligne, payés par le client : le commerçant reçoit exactement le prix. En entiers, chaque
 * frais du prestataire arrondi au-dessus (cas le pire).
 */
public final class PaymentFees {

    public static final int BASIS_POINTS = 10_000;

    private PaymentFees() {}

    /**
     * Plus petit montant à demander au client pour qu'il reste, une fois les frais d'encaissement retirés, le prix
     * et les frais du reversement : {@code brut - ceil(brut * taux) >= net} dès que {@code brut >= net / (1 - taux)}.
     *
     * @param price sous-total et livraison, en unités mineures
     */
    public static long gross(long price, int collectionRateBps, int payoutRateBps) {
        long payoutFee = Math.ceilDiv(Math.multiplyExact(price, (long) payoutRateBps), BASIS_POINTS);
        long net = Math.addExact(price, payoutFee);
        return Math.ceilDiv(Math.multiplyExact(net, (long) BASIS_POINTS), BASIS_POINTS - collectionRateBps);
    }
}
