package ci.butiki.commerce.shop;

import java.net.IDN;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Règles d'un domaine personnalisé : un vrai nom public, hors de la plateforme, en minuscules et punycode. */
final class DomainNames {

    private static final Pattern LABEL = Pattern.compile("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?");

    private DomainNames() {}

    /**
     * Forme enregistrée du domaine saisi ({@code https://} et {@code /} final tolérés), ou vide s'il est refusé :
     * adresse IP, nom à un seul niveau, {@code localhost}, domaine de la plateforme et ses sous-domaines.
     */
    static Optional<String> normalize(String input, String rootDomain) {
        if (input == null || input.length() > 300) {
            return Optional.empty();
        }
        String name = input.strip().toLowerCase(Locale.ROOT).replaceFirst("^https?://", "");
        name = name.replaceFirst("/$", "").replaceFirst("\\.$", "");
        try {
            name = IDN.toASCII(name, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException invalid) {
            return Optional.empty();
        }
        String[] labels = name.split("\\.", -1);
        if (name.length() > 253 || labels.length < 2) {
            return Optional.empty();
        }
        for (String label : labels) {
            if (!LABEL.matcher(label).matches()) {
                return Optional.empty();
            }
        }
        // Un dernier niveau sans lettre est une adresse IP.
        String top = labels[labels.length - 1];
        if (top.chars().noneMatch(Character::isLetter)
                || top.equals("localhost")
                || top.equals("local")
                || top.equals("internal")) {
            return Optional.empty();
        }
        String root = rootDomain.toLowerCase(Locale.ROOT);
        if (name.equals(root) || name.endsWith("." + root)) {
            return Optional.empty();
        }
        return Optional.of(name);
    }
}
