package ci.butiki.commerce.tenancy;

import java.util.UUID;

/** Conditions de publication posées par d'autres modules (implémenté par le module abonnements). */
public interface PublicationGate {

    /** Vrai si l'abonnement de la boutique l'autorise à être mise en ligne. */
    boolean allowsPublication(UUID shopId);
}
