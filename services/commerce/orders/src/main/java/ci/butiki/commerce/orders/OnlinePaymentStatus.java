package ci.butiki.commerce.orders;

/** État du paiement en ligne d'une boutique, vu par Paiements. */
enum OnlinePaymentStatus {
    NONE,
    PENDING,
    READY,
    SUSPENDED
}
