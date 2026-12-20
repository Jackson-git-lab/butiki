package ci.butiki.commerce.orders;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Adresse e-mail d'un client, ramenée à une forme unique pour le rapprochement : minuscules, sans espaces autour. */
final class CustomerEmails {

    static final int MAX_LENGTH = 254;
    private static final Pattern SHAPE = Pattern.compile("^[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+$");

    private CustomerEmails() {}

    /** L'adresse normalisée, ou vide si elle n'est pas valable. */
    static Optional<String> normalize(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String email = raw.strip().toLowerCase(Locale.ROOT);
        if (email.length() > MAX_LENGTH || !SHAPE.matcher(email).matches()) {
            return Optional.empty();
        }
        return Optional.of(email);
    }
}
