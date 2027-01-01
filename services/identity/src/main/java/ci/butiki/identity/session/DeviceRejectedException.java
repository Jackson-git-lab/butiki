package ci.butiki.identity.session;

/** Fermeture d'un appareil connecté refusée. */
public class DeviceRejectedException extends RuntimeException {

    public enum Reason {
        /** Inconnue, déjà fermée ou d'un autre compte : la réponse ne les distingue pas. */
        UNKNOWN,
        /** La session de la demande. */
        CURRENT
    }

    private final Reason reason;

    DeviceRejectedException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
