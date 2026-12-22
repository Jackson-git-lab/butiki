package ci.butiki.commerce.media;

import java.util.UUID;

/**
 * Entrée des images qui n'arrivent pas par une URL signée (import de produits) : mêmes types, mêmes tailles et même
 * traitement que l'envoi manuel, mais l'image est prête au retour de l'appel.
 */
public interface MediaIntake {

    /**
     * @param url plus grande taille
     * @param srcset toutes les tailles, pour {@code <img srcset>}
     */
    record Stored(UUID mediaId, String url, String srcset) {}

    /**
     * Enregistre l'image dans la boutique et la traite sur-le-champ.
     *
     * @throws MediaRejectedException type non pris en charge (reconnu aux octets), trop lourde, ou illisible
     */
    Stored store(UUID shopId, byte[] content);
}
