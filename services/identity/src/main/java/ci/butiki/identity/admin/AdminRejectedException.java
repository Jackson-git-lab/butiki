package ci.butiki.identity.admin;

import java.time.Duration;
import java.util.Optional;

/** Refus d'une action d'administration ; {@link Reason} devient le code d'erreur de l'API. */
public class AdminRejectedException extends RuntimeException {

    public enum Reason {
        /** Le rôle demandé n'est ni SUPPORT ni ADMIN. */
        INVALID_ROLE,
        /** Le compte cible n'existe pas. */
        ACCOUNT_NOT_FOUND,
        /** Un administrateur ne change pas son propre rôle. */
        SELF_CHANGE,
        /** Retirer ce rôle laisserait la plateforme sans administrateur. */
        LAST_ADMIN,
        /** Motif absent, ou hors de 3 à 500 caractères. */
        INVALID_REASON,
        /** Un compte suspendu ou en cours de suppression ne reçoit pas de rôle. */
        ACCOUNT_NOT_ACTIVE,
        /** L'adresse cherchée n'a pas la forme d'une adresse e-mail. */
        INVALID_EMAIL,
        /** Trop de recherches de comptes par ce compte de l'équipe. */
        SEARCH_LIMIT
    }

    private final Reason reason;
    private final Duration retryAfter;

    public AdminRejectedException(Reason reason) {
        this(reason, null);
    }

    AdminRejectedException(Reason reason, Duration retryAfter) {
        super(reason.name());
        this.reason = reason;
        this.retryAfter = retryAfter;
    }

    /** Délai avant de réessayer, pour {@link Reason#SEARCH_LIMIT} seulement. */
    public Optional<Duration> retryAfter() {
        return Optional.ofNullable(retryAfter);
    }

    public Reason reason() {
        return reason;
    }
}
