package ci.butiki.commerce.orders;

/**
 * Résultat de la requête agrégée des ventes : le jour et la semaine, en une seule lecture de la table.
 *
 * @param todayRevenue chiffre d'affaires en unités mineures de la devise de la boutique
 */
record SalesFigures(long todayCount, long todayRevenue, long weekCount, long weekRevenue) {}
