package ci.butiki.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limite de débit des lectures de catalogue que la vitrine garde en cache ({@code butiki.gateway.catalogue-limit}).
 *
 * @param requestsPerSecond requêtes rendues au compteur chaque seconde
 * @param burst requêtes acceptées d'un coup
 */
@ConfigurationProperties("butiki.gateway.catalogue-limit")
public record CatalogueLimitProperties(int requestsPerSecond, int burst) {}
