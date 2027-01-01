package ci.butiki.identity.team;

import java.time.Duration;
import java.util.Optional;

/** Demande sur l'équipe d'une boutique refusée, avec un code stable pour l'API. */
public class TeamRejectedException extends RuntimeException {

    public enum Reason {
        /** Le compte n'est pas, ou plus, propriétaire de la boutique. */
        NOT_OWNER,
        /** Adresse ou numéro absent, invalide, ou les deux à la fois. */
        INVALID_CONTACT,
        INVALID_NAME,
        /** Plus de place dans l'offre. */
        LIMIT_REACHED,
        ALREADY_INVITED,
        ALREADY_MEMBER,
        /** Le propriétaire ne peut être ni retiré ni partir. */
        OWNER,
        UNKNOWN_MEMBER,
        /** Lien inconnu, expiré, annulé ou déjà utilisé : la réponse ne les distingue pas. */
        UNKNOWN_INVITATION,
        /** Le compte connecté n'a pas vérifié l'adresse ou le numéro invité. */
        WRONG_ACCOUNT,
        ACCOUNT_SUSPENDED,
        TOO_MANY,
        RESEND_TOO_SOON,
        RESEND_LIMIT
    }

    private final Reason reason;
    private final Duration retryAfter;

    TeamRejectedException(Reason reason) {
        this(reason, null);
    }

    TeamRejectedException(Reason reason, Duration retryAfter) {
        super(reason.name());
        this.reason = reason;
        this.retryAfter = retryAfter;
    }

    public Reason reason() {
        return reason;
    }

    public Optional<Duration> retryAfter() {
        return Optional.ofNullable(retryAfter);
    }
}
