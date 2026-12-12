package ci.butiki.jekosim;

import java.net.URI;

/** Contrôles des corps de requête : toute valeur refusée donne un 422. */
final class Check {

    private Check() {}

    static <T> T present(T value, String field) {
        if (value == null || value instanceof String text && text.isBlank()) {
            throw ApiException.invalid(field, "Champ obligatoire");
        }
        return value;
    }

    static String length(String value, int min, int max, String field) {
        present(value, field);
        if (value.length() < min || value.length() > max) {
            throw ApiException.invalid(field, "Longueur attendue : " + min + " à " + max);
        }
        return value;
    }

    static String oneOf(String value, String field, String... allowed) {
        present(value, field);
        for (String candidate : allowed) {
            if (candidate.equals(value)) {
                return value;
            }
        }
        throw ApiException.invalid(field, "Valeur non autorisée");
    }

    static String httpsUrl(String value, String field) {
        present(value, field);
        try {
            URI uri = URI.create(value);
            if ("https".equals(uri.getScheme()) && uri.getHost() != null) {
                return value;
            }
        } catch (IllegalArgumentException e) {
            throw ApiException.invalid(field, "URL illisible");
        }
        throw ApiException.invalid(field, "URL https attendue");
    }
}
