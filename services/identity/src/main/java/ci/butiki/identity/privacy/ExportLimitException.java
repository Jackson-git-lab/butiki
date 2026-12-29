package ci.butiki.identity.privacy;

import java.time.Duration;

/** Le compte a déjà demandé tous ses exports de la journée. */
public class ExportLimitException extends RuntimeException {

    private final Duration retryAfter;

    ExportLimitException(Duration retryAfter) {
        super("Limite d'exports atteinte");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
