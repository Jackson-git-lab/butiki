package ci.butiki.commerce.shop;

/** Création de boutique refusée, avec un code stable pour l'API (voir {@link ShopErrors}). */
public class ShopRejectedException extends RuntimeException {

    public enum Reason {
        INCOMPLETE,
        INVALID_NAME,
        INVALID_COLOR,
        INVALID_SLUG,
        RESERVED_SLUG,
        SLUG_TAKEN,
        LIMIT_REACHED
    }

    private final Reason reason;

    public ShopRejectedException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
