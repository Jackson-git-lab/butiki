package ci.butiki.commerce.catalog;

import java.util.UUID;

/**
 * Une photo de produit : le média et ses adresses, recopiées à l'enregistrement pour que la vitrine n'ait pas à
 * interroger le module des médias (ADR 0003).
 *
 * @param url plus grande taille
 * @param srcset toutes les tailles, pour {@code <img srcset>}
 */
public record ProductImage(UUID mediaId, String url, String srcset) {

    static final int MAX = 8;

    boolean valid() {
        return mediaId != null
                && url != null
                && url.length() <= 500
                && url.matches("^https?://[^\\s\"'<>]+$")
                && (srcset == null || (srcset.length() <= 3000 && !srcset.matches("(?s).*[\"'<>].*")));
    }
}
