package ci.butiki.commerce.orders;

import java.util.List;

/** Demande refusée sur les codes promo du commerçant, avec un code stable pour l'API (voir {@link PromoCodeErrors}). */
public class PromoCodeRejectedException extends RuntimeException {

    public enum Reason {
        /** Champs invalides ; {@link #fields()} dit lesquels. */
        INVALID,
        /** Un autre code de la boutique porte déjà ce nom. */
        CODE_TAKEN,
        /** Le code a déjà servi : il ne se supprime pas, et ni son nom ni sa nature ne changent. */
        IN_USE,
        /** Modifié entre-temps : relire puis réessayer. */
        CONFLICT,
        NOT_FOUND
    }

    private final Reason reason;
    private final List<String> fields;

    PromoCodeRejectedException(Reason reason) {
        this(reason, List.of());
    }

    PromoCodeRejectedException(Reason reason, List<String> fields) {
        super(reason.name());
        this.reason = reason;
        this.fields = List.copyOf(fields);
    }

    public Reason reason() {
        return reason;
    }

    public List<String> fields() {
        return fields;
    }
}
