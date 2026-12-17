package ci.butiki.payments.payment;

/** Ce que paie une demande : une commande d'un commerçant, ou l'abonnement d'un commerçant à Butiki. */
enum Purpose {
    ORDER,
    SUBSCRIPTION
}
