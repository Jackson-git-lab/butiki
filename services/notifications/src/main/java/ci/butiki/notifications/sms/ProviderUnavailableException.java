package ci.butiki.notifications.sms;

/** Échec passager d'un fournisseur (délai dépassé, 5xx, 429, accès refusé) : compte pour le circuit breaker. */
class ProviderUnavailableException extends RuntimeException {

    ProviderUnavailableException(String code, Throwable cause) {
        super(code, cause);
    }

    ProviderUnavailableException(String code) {
        super(code);
    }
}
