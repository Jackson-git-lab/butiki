package ci.butiki.commerce.catalog;

import java.util.List;

/** Demande refusée sur le catalogue, avec un code stable pour l'API (voir {@link CatalogErrors}). */
public class CatalogRejectedException extends RuntimeException {

    public enum Reason {
        /** Champs invalides ; {@link #fields()} dit lesquels. */
        INVALID_PRODUCT,
        INVALID_CATEGORY,
        UNKNOWN_CATEGORY,
        CATEGORY_EXISTS,
        /** Nombre maximal de produits de l'offre atteint. */
        QUOTA_REACHED,
        /** Le produit a changé depuis sa lecture (verrou optimiste). */
        CONFLICT,
        NOT_FOUND,
        /** Retiré par l'équipe : impossible à remettre en vente. */
        PRODUCT_REMOVED
    }

    private final Reason reason;
    private final List<String> fields;

    public CatalogRejectedException(Reason reason) {
        this(reason, List.of());
    }

    public CatalogRejectedException(Reason reason, List<String> fields) {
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
