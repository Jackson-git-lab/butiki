package ci.butiki.identity.otp;

import java.time.Duration;
import java.util.Optional;

/** Demande ou vérification de code refusée ; {@link Reason} dit pourquoi, l'API en fait une réponse HTTP. */
public class OtpRejectedException extends RuntimeException {

    public enum Reason {
        /** Numéro illisible. */
        INVALID_PHONE,
        /** Adresse e-mail illisible. */
        INVALID_EMAIL,
        /** Adresse e-mail jetable (yopmail.com…). */
        DISPOSABLE_EMAIL,
        /** Code faux ; il reste des essais. */
        INVALID_CODE,
        /** Aucun code en cours : jamais demandé, expiré ou déjà utilisé. */
        EXPIRED,
        /** Trop de codes faux : numéro ou adresse bloqué un moment, de plus en plus longtemps. */
        LOCKED,
        /** Nouveau code demandé trop tôt. */
        RESEND_TOO_SOON,
        /** Trop de demandes pour ce numéro, cette adresse e-mail ou cette adresse IP. */
        TOO_MANY_REQUESTS,
        /** Compte suspendu : connexion impossible. */
        ACCOUNT_SUSPENDED,
        ACCOUNT_ERASING,
        /** Numéro déjà lié à un autre compte. */
        PHONE_TAKEN,
        SMS_UNAVAILABLE
    }

    private final Reason reason;
    private final Duration retryAfter;
    private final Integer remainingAttempts;

    private OtpRejectedException(Reason reason, Duration retryAfter, Integer remainingAttempts) {
        super(reason.name());
        this.reason = reason;
        this.retryAfter = retryAfter;
        this.remainingAttempts = remainingAttempts;
    }

    static OtpRejectedException of(Reason reason) {
        return new OtpRejectedException(reason, null, null);
    }

    static OtpRejectedException retryAfter(Reason reason, Duration retryAfter) {
        return new OtpRejectedException(reason, retryAfter, null);
    }

    static OtpRejectedException invalidCode(int remainingAttempts) {
        return new OtpRejectedException(Reason.INVALID_CODE, null, remainingAttempts);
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
