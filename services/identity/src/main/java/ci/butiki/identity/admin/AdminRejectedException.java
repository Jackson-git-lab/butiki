package ci.butiki.identity.admin;

/** Refus d'une action d'administration ; {@link Reason} devient le code d'erreur de l'API. */
public class AdminRejectedException extends RuntimeException {

    public enum Reason {
        /** Le rôle demandé n'est ni SUPPORT ni ADMIN. */
        INVALID_ROLE,
        /** Le compte cible n'existe pas. */
        ACCOUNT_NOT_FOUND,
        /** Un administrateur ne change pas son propre rôle. */
        SELF_CHANGE,
        /** Retirer ce rôle laisserait la plateforme sans administrateur. */
        LAST_ADMIN
    }

    private final Reason reason;

    public AdminRejectedException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
