package ci.butiki.commerce.tenancy;

import java.util.UUID;

/**
 * Ce qu'un module fait quand une boutique ferme, rouvre, puis quand ses données d'identité sont effacées
 * (implémenté par les modules commandes, abonnements et médias). Toujours appelé dans la boutique concernée.
 */
public interface ShopLifecycle {

    /** Une commande en cours interdit la fermeture. Appelé dans la transaction de fermeture, boutique verrouillée. */
    default boolean blocksClosure(UUID shopId) {
        return false;
    }

    /** Dans la transaction de fermeture. */
    default void closed(UUID shopId, String actor) {}

    /** Dans la transaction de réouverture. */
    default void reopened(UUID shopId, String actor) {}

    /**
     * Efface les données d'identité que garde le module, hors de toute transaction : à chacun les siennes, par lots.
     * Sûr à rejouer.
     *
     * @return faux s'il faudra recommencer
     */
    default boolean purge(UUID shopId) {
        return true;
    }
}
