package ci.butiki.commerce.orders;

/** Raison d'une annulation, publiée dans {@code commerce.order.cancelled}. */
public enum CancellationReason {
    STOCK_INSUFFICIENT,
    PAYMENT_FAILED,
    PAYMENT_EXPIRED,
    MERCHANT,
    CUSTOMER
}
