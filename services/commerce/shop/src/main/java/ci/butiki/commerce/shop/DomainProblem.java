package ci.butiki.commerce.shop;

/** Ce qu'un contrôle a trouvé de travers ; le front traduit le nom. */
enum DomainProblem {
    /** Pas d'enregistrement TXT de propriété. */
    TXT_MISSING,
    /** Un enregistrement TXT existe, sans la valeur attendue. */
    TXT_MISMATCH,
    /** Le domaine ne mène nulle part. */
    TARGET_MISSING,
    /** Le domaine mène ailleurs que vers la plateforme. */
    TARGET_WRONG,
    /** Une autre boutique sert déjà ce domaine. */
    TAKEN,
    /** Le contrôle n'a pas pu avoir lieu : ne compte pas comme un échec. */
    RESOLVER_UNAVAILABLE;

    boolean ownership() {
        return this == TXT_MISSING || this == TXT_MISMATCH;
    }

    boolean routing() {
        return this == TARGET_MISSING || this == TARGET_WRONG;
    }
}
