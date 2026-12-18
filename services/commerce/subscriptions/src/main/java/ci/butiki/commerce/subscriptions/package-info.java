/**
 * Module abonnements du service Commerce : offres, prix, essais, périodes, mise en pause et quotas.
 *
 * <p>Ce module ne lit jamais les tables d'un autre module : il communique par les interfaces du module tenancy
 * ({@code PublicationGate}, {@code PlanLimits}, {@code ShopPause}, {@code CatalogUsage}) ou par événements, pour
 * pouvoir devenir un service à part sans réécriture (ADR 0003).
 */
package ci.butiki.commerce.subscriptions;
