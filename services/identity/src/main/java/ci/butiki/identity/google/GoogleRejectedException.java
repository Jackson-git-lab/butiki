package ci.butiki.identity.google;

/** Connexion Google refusée ; l'utilisateur est renvoyé vers {@code returnPath} avec le code de l'erreur. */
public class GoogleRejectedException extends RuntimeException {

    public enum Reason {
        /** Connexion Google non configurée. */
        UNAVAILABLE("google.unavailable"),
        /** L'utilisateur a annulé chez Google. */
        CANCELLED("google.cancelled"),
        /** Retour inconnu, expiré ou déjà utilisé : peut-être une tentative de falsification. */
        INVALID_STATE("google.invalid-state"),
        /** Google a refusé le code ou le jeton d'identité est invalide. */
        FAILED("google.failed"),
        /** Adresse e-mail absente ou non vérifiée par Google. */
        EMAIL_UNVERIFIED("google.email-unverified"),
        /** Compte suspendu. */
        ACCOUNT_SUSPENDED("account.suspended"),
        /** Suppression du compte en cours. */
        ACCOUNT_ERASING("account.erasing");

        private final String code;

        Reason(String code) {
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    private final Reason reason;
    private final String returnPath;

    GoogleRejectedException(Reason reason, String returnPath) {
        this(reason, returnPath, null);
    }

    GoogleRejectedException(Reason reason, String returnPath, Throwable cause) {
        super(reason.name(), cause);
        this.reason = reason;
        this.returnPath = returnPath;
    }

    public Reason reason() {
        return reason;
    }

    public String returnPath() {
        return returnPath;
    }
}
