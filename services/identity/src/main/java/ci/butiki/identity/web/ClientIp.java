package ci.butiki.identity.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Adresse IP du client. Le service n'est joignable que par la passerelle, qui pose {@code X-Client-Ip} en écrasant
 * toute valeur envoyée par le client. Sans cet en-tête (appel direct en développement), on prend l'adresse de la
 * connexion.
 */
final class ClientIp {

    static final String HEADER = "X-Client-Ip";

    private ClientIp() {}

    static String of(HttpServletRequest request) {
        String forwarded = request.getHeader(HEADER);
        return forwarded == null || forwarded.isBlank() ? request.getRemoteAddr() : forwarded.strip();
    }
}
