package ci.butiki.commerce.tenancy;

/**
 * Un cache déclaré par un module : son nom et le type de ses valeurs (stockées en JSON dans Valkey). L'application
 * les rassemble dans un seul gestionnaire de cache ; chaque module garde ainsi ses types pour lui.
 *
 * <p>Les clés commencent toujours par l'identifiant de la boutique : une valeur en cache ne peut pas fuiter d'une
 * boutique à l'autre, même hors Row-Level Security.
 */
public record CacheDefinition(String name, Class<?> type) {}
