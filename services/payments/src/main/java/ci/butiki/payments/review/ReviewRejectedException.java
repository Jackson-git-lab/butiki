package ci.butiki.payments.review;

import org.springframework.http.HttpStatus;

/** Décision de l'équipe refusée : rien n'a été modifié. */
public class ReviewRejectedException extends RuntimeException {

    public enum Reason {
        INVALID_REASON(HttpStatus.BAD_REQUEST, "payment.invalid-reason", "Motif de 3 à 500 caractères requis"),
        INVALID_DECISION(HttpStatus.BAD_REQUEST, "payment.invalid-decision", "Décision invalide"),
        NOT_FOUND(HttpStatus.NOT_FOUND, "payment.not-found", "Transfert inconnu"),
        NOT_IN_REVIEW(HttpStatus.CONFLICT, "payment.not-in-review", "Ce transfert n'attend pas de vérification"),
        TOO_EARLY(HttpStatus.CONFLICT, "payment.review-too-early", "Essai trop récent pour le dire jamais parti"),
        TRANSFER_FOUND(HttpStatus.CONFLICT, "payment.transfer-found", "Jèko connaît ce transfert"),
        TRANSFER_MISMATCH(
                HttpStatus.CONFLICT, "payment.transfer-mismatch", "Ce transfert n'est pas celui de cet ordre"),
        BUSY(HttpStatus.CONFLICT, "payment.busy", "Transfert en cours de traitement"),
        NOT_RETRYABLE(HttpStatus.CONFLICT, "payment.not-retryable", "Ce virement ne peut pas être relancé"),
        PROVIDER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "payment.provider-unavailable", "Jèko ne répond pas");

        final HttpStatus status;
        final String code;
        final String title;

        Reason(HttpStatus status, String code, String title) {
            this.status = status;
            this.code = code;
            this.title = title;
        }
    }

    private final Reason reason;

    public ReviewRejectedException(Reason reason) {
        super(reason.code);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
