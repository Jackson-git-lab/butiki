package ci.butiki.identity.mfa;

import java.time.Duration;
import java.util.Optional;

/** Demande de validation en deux étapes refusée ; {@link Reason} dit pourquoi, l'API en fait une réponse HTTP. */
public class MfaRejectedException extends RuntimeException {

    public enum Reason {
        /** La validation en deux étapes est déjà active. */
        ALREADY_ENABLED,
        /** Elle n'est pas active. */
        NOT_ENABLED,
        /** Code faux, déjà utilisé ou illisible ; il reste des essais. */
        INVALID_CODE,
        /** L'activation commencée a expiré, ou n'a jamais été commencée. */
        SETUP_EXPIRED,
        /** Trop de codes faux : compte bloqué un moment, de plus en plus longtemps. */
        LOCKED,
        /** Connexion trop ancienne pour une opération sensible. */
        REAUTHENTICATION_REQUIRED,
        /** La session n'a pas encore saisi le second facteur du compte : opération de sécurité refusée. */
        MFA_REQUIRED,
        /** Compteurs indisponibles : dans le doute, on refuse. */
        UNAVAILABLE
    }

    private final Reason reason;
    private final Duration retryAfter;
    private final Integer remainingAttempts;

    private MfaRejectedException(Reason reason, Duration retryAfter, Integer remainingAttempts) {
        super(reason.name());
        this.reason = reason;
        this.retryAfter = retryAfter;
        this.remainingAttempts = remainingAttempts;
    }

    static MfaRejectedException of(Reason reason) {
        return new MfaRejectedException(reason, null, null);
    }

    static MfaRejectedException locked(Duration retryAfter) {
        return new MfaRejectedException(Reason.LOCKED, retryAfter, null);
    }

    static MfaRejectedException invalidCode(int remainingAttempts) {
        return new MfaRejectedException(Reason.INVALID_CODE, null, remainingAttempts);
    }

    public Reason reason() {
        return reason;
    }

    public Optional<Duration> retryAfter() {
        return Optional.ofNullable(retryAfter);
    }

    public Optional<Integer> remainingAttempts() {
        return Optional.ofNullable(remainingAttempts);
    }
}
