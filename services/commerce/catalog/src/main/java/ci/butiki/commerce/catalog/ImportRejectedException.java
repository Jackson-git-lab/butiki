package ci.butiki.commerce.catalog;

import java.util.Map;
import org.springframework.http.HttpStatus;

/** Import refusé en bloc (fichier ou offre) ; le {@code code} est celui de l'API, les propriétés l'accompagnent. */
class ImportRejectedException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Map<String, Object> properties;

    ImportRejectedException(HttpStatus status, String code, String message, Map<String, Object> properties) {
        super(message);
        this.status = status;
        this.code = code;
        this.properties = Map.copyOf(properties);
    }

    static ImportRejectedException file(String code, String message) {
        return new ImportRejectedException(HttpStatus.BAD_REQUEST, code, message, Map.of());
    }

    static ImportRejectedException file(String code, String message, Map<String, Object> properties) {
        return new ImportRejectedException(HttpStatus.BAD_REQUEST, code, message, properties);
    }

    static ImportRejectedException featureUnavailable() {
        return new ImportRejectedException(
                HttpStatus.FORBIDDEN,
                "plan.feature-unavailable",
                "L'import de produits n'est pas inclus dans l'offre de la boutique",
                Map.of("feature", "csv-import"));
    }

    static ImportRejectedException tooLarge() {
        return new ImportRejectedException(
                HttpStatus.CONTENT_TOO_LARGE,
                "import.too-large",
                "Fichier trop volumineux",
                Map.of("maxBytes", ImportLimits.MAX_BYTES));
    }

    static ImportRejectedException quotaReached(int remaining, int requested) {
        return new ImportRejectedException(
                HttpStatus.CONFLICT,
                "catalog.quota-reached",
                "Nombre maximal de produits atteint",
                Map.of("remaining", remaining, "requested", requested));
    }

    HttpStatus status() {
        return status;
    }

    String code() {
        return code;
    }

    Map<String, Object> properties() {
        return properties;
    }
}
