package ci.butiki.commerce.catalog;

/** Demande refusée sur les signalements, avec un code stable pour l'API (voir {@link ReportErrors}). */
class ReportRejectedException extends RuntimeException {

    enum Reason {
        INVALID_REPORT,
        /** Motif de décision hors de 3 à 500 caractères, ou décision absente. */
        INVALID_DECISION,
        NOT_FOUND,
        ALREADY_DECIDED,
        NOT_REMOVED
    }

    private final Reason reason;

    ReportRejectedException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    Reason reason() {
        return reason;
    }
}
