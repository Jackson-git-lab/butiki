package ci.butiki.payments.account;

/** Statut publié par {@code payments.account.changed} (contracts/events). */
enum OnlinePaymentStatus {
    NONE,
    PENDING,
    READY,
    SUSPENDED
}
