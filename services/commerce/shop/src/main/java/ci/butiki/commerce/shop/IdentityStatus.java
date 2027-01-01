package ci.butiki.commerce.shop;

/** Statut du compte de paiement tel que le publie {@code payments.account.changed}. */
enum IdentityStatus {
    NONE,
    PENDING,
    READY,
    SUSPENDED
}
