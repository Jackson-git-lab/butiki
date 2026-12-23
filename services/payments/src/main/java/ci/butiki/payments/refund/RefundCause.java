package ci.butiki.payments.refund;

/** Ce qui a déclenché le remboursement. */
public enum RefundCause {
    /** Le commerçant rembourse une commande payée. */
    ORDER_REFUNDED,
    /** Commerce n'a pas pu appliquer le paiement à la commande (paiement tardif, par exemple). */
    PAYMENT_DECLINED
}
