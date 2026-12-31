package ci.butiki.commerce.privacy;

import java.util.List;
import java.util.UUID;

/** Contacts vérifiés et boutiques possédées du compte connecté, donnés par Identité. */
public interface SubjectLookup {

    /** @param phone présent seulement s'il est vérifié, comme {@code email} */
    record Subject(UUID accountId, String phone, String email, List<UUID> ownedShopIds) {}

    /**
     * Ouvre la part « commandes » d'un export : Identité applique la limite quotidienne et prévient le titulaire.
     *
     * @throws RefusedException Identité refuse l'export (second facteur, authentification, limite)
     * @throws UnavailableException Identité ne répond pas
     */
    Subject current(String accessToken);

    class RefusedException extends RuntimeException {

        private final int status;
        private final String code;
        private final Long retryAfterSeconds;

        public RefusedException(int status, String code, Long retryAfterSeconds) {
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

        public UnavailableException(Throwable cause) {
            super(cause);
        }
    }
}
