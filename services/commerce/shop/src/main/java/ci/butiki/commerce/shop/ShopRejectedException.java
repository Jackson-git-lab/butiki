package ci.butiki.commerce.shop;

import java.util.List;

/** Demande sur une boutique refusée, avec un code stable pour l'API (voir {@link ShopErrors}). */
public class ShopRejectedException extends RuntimeException {

    public enum Reason {
        INCOMPLETE,
        INVALID_NAME,
        INVALID_COLOR,
        INVALID_SLUG,
        RESERVED_SLUG,
        SLUG_TAKEN,
        LIMIT_REACHED,
        /** Informations légales incomplètes ou invalides ; {@link #fields()} dit lesquelles. */
        INVALID_LEGAL,
        /** Apparence invalide ; {@link #fields()} dit quels champs. */
        INVALID_THEME,
        /** Pays inconnu ou pas encore ouvert aux inscriptions. */
        UNAVAILABLE_COUNTRY,
        /** Publication refusée : informations légales absentes. */
        LEGAL_INCOMPLETE,
        /** Publication refusée : boutique suspendue ou fermée. */
        NOT_PUBLISHABLE,
        /** Publication refusée : l'abonnement n'est pas actif (essai, essai terminé ou boutique en pause). */
        SUBSCRIPTION_REQUIRED,
        /** Motif de modération absent ou hors de 3 à 500 caractères. */
        INVALID_MODERATION_REASON,
        /** Action de modération impossible depuis le statut actuel (déjà suspendue, déjà active…). */
        MODERATION_NOT_ALLOWED,
        /** Filtre ou action de l'administration invalide. */
        INVALID_FILTER,
        /** La boutique est fermée : ses réglages ne changent plus. */
        CLOSED,
        /** Fermeture refusée : le nom retapé n'est pas celui de la boutique. */
        NAME_MISMATCH,
        /** Fermeture refusée : une commande n'est pas terminée. */
        ORDERS_IN_PROGRESS,
        /** Réouverture refusée : boutique pas fermée, délai passé ou données déjà effacées. */
        NOT_REOPENABLE,
        /** Publicité ou réglage invalide ; {@link #fields()} dit quels champs. */
        INVALID_AD,
        /** Nombre maximal de bannières ou d'emplacements atteint. */
        AD_LIMIT,
        /** La publicité ou la liste a changé depuis sa lecture. */
        AD_CONFLICT,
        AD_NOT_FOUND,
        /** Décision sur le badge impossible depuis l'état actuel, ou nom changé depuis l'examen. */
        VERIFICATION_NOT_ALLOWED
    }

    private final Reason reason;
    private final List<String> fields;

    public ShopRejectedException(Reason reason) {
        this(reason, List.of());
    }

    private ShopRejectedException(Reason reason, List<String> fields) {
        super(reason.name());
        this.reason = reason;
        this.fields = List.copyOf(fields);
    }

    static ShopRejectedException invalidLegal(List<String> fields) {
        return new ShopRejectedException(Reason.INVALID_LEGAL, fields);
    }

    static ShopRejectedException invalidTheme(List<String> fields) {
        return new ShopRejectedException(Reason.INVALID_THEME, fields);
    }

    static ShopRejectedException invalidAd(List<String> fields) {
        return new ShopRejectedException(Reason.INVALID_AD, fields);
    }

    /** Champs en cause, pour {@link Reason#INVALID_LEGAL}, {@link Reason#INVALID_THEME} et {@link Reason#INVALID_AD}. */
    public List<String> fields() {
        return fields;
    }

    public Reason reason() {
        return reason;
    }
}
