package ci.butiki.commerce.shop;

/** État d'un domaine personnalisé. {@code ACTIVE} et {@code FAILING} sont servis. */
enum CustomDomainStatus {
    PENDING,
    ACTIVE,
    FAILING,
    DISABLED;

    boolean served() {
        return this == ACTIVE || this == FAILING;
    }
}
