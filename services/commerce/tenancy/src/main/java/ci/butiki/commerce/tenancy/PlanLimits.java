package ci.butiki.commerce.tenancy;

import java.util.Optional;
import java.util.UUID;

/** Plafonds de l'offre d'une boutique (implémenté par le module abonnements, lu par les autres). */
public interface PlanLimits {

    /**
     * Plafonds de l'offre payée ; vide tant que la boutique est en essai (chaque module garde alors son plafond par
     * défaut).
     */
    Optional<Limits> forShop(UUID shopId);

    /**
     * @param maxStaff {@code null} : pas de plafond
     */
    record Limits(String planCode, int maxProducts, Integer maxStaff) {}
}
