package ci.butiki.jekosim;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.stereotype.Component;

/** En-têtes {@code X-API-KEY} et {@code X-API-KEY-ID} : clé du Service Provider ou clé plateforme d'un marchand. */
@Component
class Auth {

    private final SimProperties properties;
    private final SimState state;

    Auth(SimProperties properties, SimState state) {
        this.properties = properties;
        this.state = state;
    }

    /** Routes {@code /service_providers/*} : clé entreprise seulement. */
    void partner(HttpServletRequest request) {
        if (!isPartner(request)) {
            platformKey(request);
            throw ApiException.forbidden();
        }
    }

    /** Routes d'argent : clé plateforme seulement, limitée au magasin dédié du marchand. */
    SimState.Business merchant(HttpServletRequest request) {
        if (isPartner(request)) {
            throw ApiException.forbidden();
        }
        return platformKey(request);
    }

    private boolean isPartner(HttpServletRequest request) {
        return properties.partner().keyId().equals(request.getHeader("X-API-KEY-ID"))
                && same(properties.partner().key(), request.getHeader("X-API-KEY"));
    }

    private SimState.Business platformKey(HttpServletRequest request) {
        synchronized (state) {
            SimState.ApiKey key = state.apiKeys.get(request.getHeader("X-API-KEY-ID"));
            if (key == null || !same(key.key(), request.getHeader("X-API-KEY"))) {
                throw ApiException.unauthorized();
            }
            return state.business(key.businessId());
        }
    }

    private static boolean same(String expected, String actual) {
        return actual != null
                && MessageDigest.isEqual(
                        expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }
}
