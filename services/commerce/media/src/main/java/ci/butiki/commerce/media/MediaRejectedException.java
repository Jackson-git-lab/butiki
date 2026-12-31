package ci.butiki.commerce.media;

/** Demande refusée sur un média, avec un code stable pour l'API (voir {@link MediaErrors}). */
public class MediaRejectedException extends RuntimeException {

    public enum Reason {
        /** Ni JPEG, ni PNG, ni WebP. */
        UNSUPPORTED_TYPE,
        /** Plus lourd que la limite. */
        TOO_LARGE,
        /** Le fichier n'a pas été envoyé, ou pas avec la taille annoncée. */
        NOT_UPLOADED,
        NOT_FOUND,
        /** La boutique est fermée : plus rien ne s'y ajoute. */
        SHOP_CLOSED
    }

    private final Reason reason;

    public MediaRejectedException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
