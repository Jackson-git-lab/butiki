package ci.butiki.payments.review;

import ci.butiki.payments.jeko.OperationStatus;

/** Ce que Jèko a répondu pendant une décision. */
public enum Observed {
    SUCCESS,
    PENDING,
    ERROR,
    /** Toute la liste a été lue sans trouver le transfert. */
    ABSENT;

    /** @param status {@code null} : introuvable dans une liste lue en entier */
    public static Observed of(OperationStatus status) {
        return status == null ? ABSENT : valueOf(status.name());
    }
}
