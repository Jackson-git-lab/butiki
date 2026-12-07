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
        ACCOUNT_SUSPENDED
    }

    private final Reason reason;

    SessionRejectedException(Reason reason) {
        super(reason.name(), null, false, false);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    /** Faut-il effacer les cookies ? Pas pour {@link Reason#SUPERSEDED} : ils contiennent déjà le bon jeton. */
    public boolean clearsCookies() {
        return reason != Reason.SUPERSEDED;
    }
}
