package ci.butiki.commerce.orders;

/** Moyen de paiement choisi par le client. */
public enum PaymentMethod {
    WAVE,
    CARD,
    CASH_ON_DELIVERY;

    /** Payé en ligne avant la préparation ; sinon, payé au livreur. */
    public boolean isOnline() {
        return this != CASH_ON_DELIVERY;
    }
}
