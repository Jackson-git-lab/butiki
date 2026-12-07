package ci.butiki.identity.google;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Page où renvoyer l'utilisateur après la connexion. Seul un chemin de notre propre site est accepté : sinon un lien
 * piégé ({@code ?redirect=https://faux-butiki.com}) enverrait la personne, tout juste connectée, sur un autre site.
 */
final class ReturnPaths {

    private ReturnPaths() {}

    static String sanitize(String path) {
        if (path == null
                || path.length() > 512
                || !path.startsWith("/")
                // « //site.com » et « /\site.com » sont compris par les navigateurs comme un autre site.
                || path.startsWith("//")
                || path.startsWith("/\\")
                || path.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            return "/";
        }
        try {
            URI uri = new URI(path);
            return uri.getScheme() == null && uri.getAuthority() == null ? path : "/";
        } catch (URISyntaxException e) {
            return "/";
        }
    }
}
