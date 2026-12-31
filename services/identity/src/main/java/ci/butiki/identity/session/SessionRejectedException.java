package ci.butiki.identity.session;

/** Jeton de rafraîchissement refusé. */
public class SessionRejectedException extends RuntimeException {

    public enum Reason {
        /** Pas de cookie. */
        MISSING,
        /** Jeton inconnu, expiré, ou session fermée. */
        INVALID,
        /** Jeton échangé il y a un instant par une autre requête : le navigateur a déjà le suivant. */
        SUPERSEDED,
        /** Jeton déjà échangé qui revient : la session est fermée. */
        REUSED,
        ACCOUNT_SUSPENDED,
        ACCOUNT_ERASING,
        /** La boutique demandée n'est pas l'une de celles du compte. */
        NOT_MEMBER
    }

    private final Reason reason;

    SessionRejectedException(Reason reason) {
        super(reason.name(), null, false, false);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    /**
     * Faut-il effacer les cookies ? Pas pour {@link Reason#SUPERSEDED} : ils contiennent déjà le bon jeton. Ni pour
     * {@link Reason#NOT_MEMBER} : la session reste valable.
     */
    public boolean clearsCookies() {
        return reason != Reason.SUPERSEDED && reason != Reason.NOT_MEMBER;
    }
}
