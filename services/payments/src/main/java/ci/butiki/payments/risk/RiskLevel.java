package ci.butiki.payments.risk;

/** Palier d'un dossier, d'après son score. {@code NONE} n'ouvre pas de dossier. */
enum RiskLevel {
    NONE,
    LOG,
    MERCHANT,
    REVIEW
}
