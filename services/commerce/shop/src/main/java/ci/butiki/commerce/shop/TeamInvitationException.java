package ci.butiki.commerce.shop;

import java.util.Optional;

/** Invitation refusée par Identité, ou Identité injoignable : la réponse reprend son statut et son code. */
class TeamInvitationException extends RuntimeException {

    private final int status;
    private final String code;
    private final String title;
    private final Long retryAfterSeconds;

    TeamInvitationException(int status, String code, String title, Long retryAfterSeconds) {
        super(code);
        this.status = status;
        this.code = code;
        this.title = title;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    int status() {
        return status;
    }

    String code() {
        return code;
    }

    String title() {
        return title;
    }

    Optional<Long> retryAfterSeconds() {
        return Optional.ofNullable(retryAfterSeconds);
    }
}
