/**
 * Module commandes du service Commerce : panier, commandes, saga commande-paiement-stock.
 *
 * <p>Ce module ne lit jamais les tables d'un autre module : il communique par son API publique ou par
 * événements, pour pouvoir devenir un service à part sans réécriture (ADR 0003).
 */
package ci.butiki.commerce.orders;
