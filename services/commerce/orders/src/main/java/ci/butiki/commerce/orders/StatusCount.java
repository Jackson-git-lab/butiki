package ci.butiki.commerce.orders;

/** Nombre de commandes d'un statut (résultat de la requête de comptage). */
record StatusCount(OrderStatus status, long count) {}
