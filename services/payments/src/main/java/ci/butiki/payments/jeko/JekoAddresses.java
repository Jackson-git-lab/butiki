package ci.butiki.payments.jeko;

import java.net.URI;
import java.util.List;
import java.util.Locale;

/** Adresses autorisées : celle de l'API, et celles vers lesquelles Jèko peut envoyer un navigateur. */
class JekoAddresses {

    static final URI PRODUCTION = URI.create("https://api.jeko.africa");

    private final URI baseUrl;
    private final boolean simulator;
    private final List<String> redirectHosts;

    /** @throws IllegalStateException au démarrage, si l'adresse de l'API n'est pas acceptable */
    JekoAddresses(URI baseUrl, boolean simulator, List<String> redirectHosts) {
        boolean acceptable = simulator
                ? baseUrl.getHost() != null && isWeb(baseUrl.getScheme()) && baseUrl.getRawUserInfo() == null
                : PRODUCTION.equals(baseUrl) || URI.create(PRODUCTION + "/").equals(baseUrl);
        if (!acceptable) {
            throw new IllegalStateException("butiki.payments.jeko.base-url doit être " + PRODUCTION
                    + " (une autre adresse n'est permise qu'avec butiki.payments.jeko.simulator=true)");
        }
        this.baseUrl = baseUrl;
        this.simulator = simulator;
        this.redirectHosts = List.copyOf(redirectHosts);
    }

    /** Contrôle une adresse reçue de Jèko avant qu'elle soit donnée à un navigateur. */
    URI browserUrl(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw JekoException.unreadable("invalid-redirect-url");
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        boolean trusted = "https".equals(uri.getScheme())
                && redirectHosts.stream().anyMatch(allowed -> host.equals(allowed) || host.endsWith("." + allowed));
        // Faux Jèko : son adresse vue par Paiements, ou celle que le navigateur voit sur la machine de développement.
        boolean simulated = simulator
                && (host.equalsIgnoreCase(baseUrl.getHost()) || host.equals("localhost"))
                && isWeb(uri.getScheme());
        if (uri.getRawUserInfo() != null || !(trusted || simulated)) {
            throw JekoException.unreadable("untrusted-redirect-url");
        }
        return uri;
    }

    private static boolean isWeb(String scheme) {
        return "https".equals(scheme) || "http".equals(scheme);
    }
}
