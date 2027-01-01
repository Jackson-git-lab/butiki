package ci.butiki.commerce.tenancy;

import java.util.Optional;
import java.util.UUID;

/**
 * Images de la boutique courante, pour les modules qui les affichent (implémenté par le module médias) : ils n'ont pas
 * à lire ses tables (ADR 0003).
 */
public interface MediaImages {

    /**
     * @param url plus grande taille
     * @param srcset toutes les tailles, pour {@code <img srcset>}
     */
    record Image(String url, String srcset) {}

    /** L'image de ce média, s'il est à la boutique courante et prêt. */
    Optional<Image> ready(UUID mediaId);
}
