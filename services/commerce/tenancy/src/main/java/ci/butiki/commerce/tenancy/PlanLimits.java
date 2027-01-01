package ci.butiki.commerce.tenancy;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Plafonds et fonctions de l'offre d'une boutique (implémenté par le module abonnements, lu par les autres). */
public interface PlanLimits {

    /** Employés : sans elle, leur accès est fermé sans rien supprimer. */
    String TEAM = "TEAM";

    /** Import de produits par fichier CSV. */
    String CSV_IMPORT = "CSV_IMPORT";

    /** Recherche avancée de la vitrine. */
    String ADVANCED_SEARCH = "ADVANCED_SEARCH";

    /** Export comptable des ventes et des factures. */
    String ACCOUNTING = "ACCOUNTING";

    /** Domaine du commerçant sur sa vitrine. */
    String CUSTOM_DOMAIN = "CUSTOM_DOMAIN";

    /** Plusieurs points de retrait. */
    String PICKUP = "PICKUP";

    /**
     * Plafonds de l'offre payée ; vide tant que la boutique est en essai (chaque module garde alors son plafond par
     * défaut).
     */
    Optional<Limits> forShop(UUID shopId);

    /** La boutique a une offre payée qui inclut cette fonction (catalogue {@code subscriptions.plan_features}). */
    default boolean includes(UUID shopId, String feature) {
        return forShop(shopId).map(l -> l.has(feature)).orElse(false);
    }

    /**
     * @param maxStaff {@code null} : pas de plafond
     * @param csvImport l'offre inclut l'import de produits par fichier CSV
     * @param features fonctions incluses dans l'offre
     */
    record Limits(String planCode, int maxProducts, Integer maxStaff, boolean csvImport, Set<String> features) {

        public Limits {
            Set<String> all = new HashSet<>(features);
            if (csvImport) {
                all.add(CSV_IMPORT);
            }
            features = Set.copyOf(all);
            csvImport = features.contains(CSV_IMPORT);
        }

        public Limits(String planCode, int maxProducts, Integer maxStaff, boolean csvImport) {
            this(planCode, maxProducts, maxStaff, csvImport, Set.of());
        }

        public Limits(String planCode, int maxProducts, Integer maxStaff) {
            this(planCode, maxProducts, maxStaff, false, Set.of());
        }

        public boolean has(String feature) {
            return features.contains(feature);
        }
    }
}
