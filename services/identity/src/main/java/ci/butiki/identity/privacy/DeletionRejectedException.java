package ci.butiki.identity.privacy;

/** Refus d'une demande ou d'une annulation de suppression. */
public class DeletionRejectedException extends RuntimeException {

    public enum Reason {
        /** La suppression des comptes n'est pas activée. */
        UNAVAILABLE,
        /** Un compte de l'équipe Butiki perd d'abord son rôle. */
        PLATFORM_ROLE,
        ALREADY_REQUESTED,
        /** La suppression a commencé : elle ne s'annule plus. */
        STARTED,
        UNKNOWN_LINK
    }

    private final Reason reason;

    DeletionRejectedException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
