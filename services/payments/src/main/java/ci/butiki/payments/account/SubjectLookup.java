package ci.butiki.payments.account;

import java.util.List;
import java.util.UUID;

/** Boutiques possédées par le compte connecté, données par Identité au début d'un export. */
interface SubjectLookup {

    record Subject(UUID accountId, List<UUID> ownedShopIds) {}

    /**
     * Ouvre la part « paiements » d'un export : Identité applique la limite quotidienne et prévient le titulaire.
     *
     * @throws RefusedException Identité refuse l'export (second facteur, authentification, limite)
     * @throws UnavailableException Identité ne répond pas
     */
    Subject current(String accessToken);

    class RefusedException extends RuntimeException {

        private final int status;
        private final String code;
        private final Long retryAfterSeconds;

        RefusedException(int status, String code, Long retryAfterSeconds) {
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
            super(cause);
        }
    }
}
