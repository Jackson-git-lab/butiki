package ci.butiki.jekosim;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Erreur au format de l'API Jèko : {@code {id, message, extras}}. */
public class ApiException extends RuntimeException {

    private final int status;
    private final String id;
    private final transient Object extras;

    public ApiException(int status, String id, String message) {
        this(status, id, message, null);
    }

    private ApiException(int status, String id, String message, Object extras) {
        super(message);
        this.status = status;
        this.id = id;
        this.extras = extras;
    }

    static ApiException invalid(String field, String message) {
        return new ApiException(
                422,
                "validation_error",
                "Validation error",
                Map.of("errors", List.of(Map.of("field", field, "message", message))));
    }

    static ApiException unauthorized() {
        return new ApiException(401, "unauthorized", "Unauthorized");
    }

    static ApiException forbidden() {
        return new ApiException(403, "forbidden_action", "Forbidden");
    }

    int status() {
        return status;
    }

    Map<String, Object> body() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", id);
        body.put("message", getMessage());
        if (extras != null) {
            body.put("extras", extras);
        }
        return body;
    }
}
