package ci.butiki.commerce.vitrine;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param url adresse interne de la vitrine ; vide, aucun appel
 * @param revalidateToken secret partagé avec la vitrine (VITRINE_REVALIDATE_TOKEN)
 */
@ConfigurationProperties("butiki.vitrine")
record VitrineProperties(URI url, String revalidateToken) {}
