package ci.butiki.identity.account;

import java.util.Locale;
import java.util.regex.Pattern;

/** Normalise une adresse e-mail : sans espaces autour, en minuscules, pour que l'unicité ignore la casse. */
public final class Emails {

    /** Contrôle volontairement simple : la vraie vérification est l'e-mail de confirmation. */
    private static final Pattern SHAPE = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private Emails() {}

    public static String normalize(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Adresse e-mail manquante");
        }
        String email = raw.strip().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !SHAPE.matcher(email).matches()) {
            throw new IllegalArgumentException("Adresse e-mail invalide");
        }
        return email;
    }
}
