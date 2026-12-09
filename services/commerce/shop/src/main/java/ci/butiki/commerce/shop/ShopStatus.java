package ci.butiki.commerce.shop;

public enum ShopStatus {
    /** En cours de création : la vitrine n'est pas encore visible. */
    DRAFT,
    PUBLISHED,
    /** Suspendue par la plateforme (abonnement impayé, signalement). */
    SUSPENDED,
    CLOSED
}
