package ci.butiki.payments.jeko;

/** Les deux en-têtes d'authentification de Jèko ({@code X-API-KEY-ID}, {@code X-API-KEY}). */
public record ApiCredentials(String keyId, String key) {

    @Override
    public String toString() {
        return "ApiCredentials[***]";
    }
}
