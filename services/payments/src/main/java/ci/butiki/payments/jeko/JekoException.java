package ci.butiki.payments.jeko;

import java.time.Duration;

/**
 * Appel à Jèko qui n'a pas abouti. Le message ne reprend jamais le corps de la réponse ni les en-têtes : ils peuvent
 * contenir une clé ou des données personnelles.
 */
public class JekoException extends RuntimeException {

    /** Ce qu'on sait de l'effet de la demande : c'est lui qui décide si on peut la renvoyer. */
    public enum Outcome {
        /** Refus de Jèko : renvoyer la même demande ne changera rien. */
        REJECTED,
        /** Rien n'a été traité. */
        NOT_SENT,
        /** La demande a pu être traitée : à vérifier avant tout nouvel essai. */
        UNKNOWN
    }

    private final Outcome outcome;
    private final int status;
    private final String errorId;
    private final boolean retryable;
    private final Duration retryAfter;

    JekoException(
            Outcome outcome, int status, String errorId, boolean retryable, Duration retryAfter, Throwable cause) {
        super("Jèko : " + outcome + (status > 0 ? " http " + status : "") + " (" + errorId + ")", cause);
        this.outcome = outcome;
        this.status = status;
        this.errorId = errorId;
        this.retryable = retryable;
        this.retryAfter = retryAfter;
    }

    static JekoException notSent(String reason) {
        return new JekoException(Outcome.NOT_SENT, 0, reason, false, null, null);
    }

    static JekoException unreadable(String reason) {
        return new JekoException(Outcome.UNKNOWN, 0, reason, false, null, null);
    }

    public Outcome outcome() {
        return outcome;
    }

    /** Code HTTP, ou 0 sans réponse. */
    public int status() {
        return status;
    }

    /** Champ {@code id} de l'erreur Jèko, ou la raison locale ({@code circuit-open}, {@code rate-limited}…). */
    public String errorId() {
        return errorId;
    }

    /** Panne passagère qu'une nouvelle tentative immédiate peut franchir. */
    boolean retryable() {
        return retryable;
    }

    Duration retryAfter() {
        return retryAfter;
    }
}
