package ci.butiki.commerce.catalog;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Vérifie la forme d'une adresse d'image, sans réseau : schéma, identifiants, port, domaine autorisé. */
final class ImageUrls {

    static final int MAX_LENGTH = 2000;

    private ImageUrls() {}

    /**
     * @param host sans crochets pour une adresse IPv6, sans point final
     * @param path chemin et requête, tels qu'envoyés
     */
    record Target(URI uri, boolean https, String host, int port, String path) {

        /** Valeur de l'en-tête Host. */
        String hostHeader() {
            String name = host.contains(":") ? "[" + host + "]" : host;
            return port == (https ? 443 : 80) ? name : name + ":" + port;
        }
    }

    static Target parse(String raw, ImportImageProperties properties) {
        if (raw == null
                || raw.isBlank()
                || raw.length() > MAX_LENGTH
                || raw.chars().anyMatch(c -> c <= ' ' || c >= 127)) {
            throw new ImageFailure(ImageFailure.INVALID);
        }
        URI uri;
        try {
            uri = new URI(raw);
        } catch (URISyntaxException e) {
            throw new ImageFailure(ImageFailure.INVALID);
        }
        return parse(uri, properties);
    }

    static Target parse(URI uri, ImportImageProperties properties) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        boolean https = scheme.equals("https");
        if (!https && !(scheme.equals("http") && properties.allowHttp())) {
            throw new ImageFailure(ImageFailure.BLOCKED);
        }
        if (uri.getRawUserInfo() != null || uri.getRawAuthority() == null) {
            throw new ImageFailure(ImageFailure.BLOCKED);
        }
        String host = uri.getHost();
        if (host == null || host.isEmpty()) {
            throw new ImageFailure(ImageFailure.INVALID);
        }
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        final String name = host.toLowerCase(Locale.ROOT).replaceAll("\\.+$", "");
        int port = uri.getPort() == -1 ? (https ? 443 : 80) : uri.getPort();
        if (!properties.ports().contains(port)) {
            throw new ImageFailure(ImageFailure.BLOCKED);
        }
        if (!properties.allowedDomains().isEmpty()
                && properties.allowedDomains().stream()
                        .map(d -> d.toLowerCase(Locale.ROOT).replaceAll("^\\.+|\\.+$", ""))
                        .noneMatch(d -> name.equals(d) || name.endsWith("." + d))) {
            throw new ImageFailure(ImageFailure.BLOCKED);
        }
        String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        if (uri.getRawQuery() != null) {
            path += "?" + uri.getRawQuery();
        }
        return new Target(uri, https, name, port, path);
    }
}
