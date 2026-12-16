package ci.butiki.payments.account;

import java.net.URI;
import java.util.UUID;

/** Ce que Paiements demande à Identité pendant un changement de numéro, au nom du propriétaire connecté. */
interface IdentityOtp {

    void sendCode(UUID shopId, String accessToken, String phone, String language);

    void verifyCode(UUID shopId, String accessToken, String phone, String code);

    void notifyChange(UUID shopId, String accessToken, String previousNumber, String newMasked, URI cancelUrl);

    /** Refus à rendre tel quel au navigateur : numéro ou code incorrect, trop de demandes. */
    class RejectedException extends RuntimeException {

        private final int status;
        private final String code;
        private final Long retryAfterSeconds;

        RejectedException(int status, String code, Long retryAfterSeconds) {
            super(code);
            this.status = status;
            this.code = code;
            this.retryAfterSeconds = retryAfterSeconds;
        }

        int status() {
            return status;
        }

        String code() {
            return code;
        }

        Long retryAfterSeconds() {
            return retryAfterSeconds;
        }
    }

    class UnavailableException extends RuntimeException {
        UnavailableException(Throwable cause) {
            super("Identité ne répond pas", cause);
        }
    }
}
