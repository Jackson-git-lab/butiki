package ci.butiki.commerce.tenancy;

import java.time.Instant;
import java.util.UUID;

/**
 * Mise en pause d'une boutique pour impayé (implémenté par le module shop). Sans effet sur la modération ni sur la
 * publication : la pause se pose et se lève à part, et ne supprime rien. À appeler dans la boutique courante et dans
 * une transaction, pour qu'elle suive celle de l'abonnement.
 */
public interface ShopPause {

    void pause(UUID shopId, Instant at);

    void resume(UUID shopId);
}
