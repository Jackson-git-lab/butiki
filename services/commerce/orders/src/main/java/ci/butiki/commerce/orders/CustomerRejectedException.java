package ci.butiki.commerce.orders;

import java.util.List;

/** Demande refusée sur les clients du commerçant, avec un code stable pour l'API (voir {@link CustomerErrors}). */
public class CustomerRejectedException extends RuntimeException {

    public enum Reason {
        /** Champs invalides ; {@link #fields()} dit lesquels. */
        INVALID,
        NOT_FOUND,
        /** Un autre client de la boutique porte déjà cette adresse e-mail. */
        EMAIL_TAKEN,
        /** Le client est effacé : sa fiche n'est plus modifiable. */
        ERASED,
        /** Modifié entre-temps : relire puis réessayer. */
        CONFLICT
    }

    private final Reason reason;
    private final List<String> fields;

    CustomerRejectedException(Reason reason) {
        this(reason, List.of());
    }

    CustomerRejectedException(Reason reason, List<String> fields) {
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
