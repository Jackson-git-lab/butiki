package ci.butiki.commerce.orders;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Numéro de téléphone du client, ramené au format international ({@code +2250712345678}).
 *
 * <p>Accepte la saisie courante : espaces, points, tirets, parenthèses, préfixe « 00 », ou numéro ivoirien à 10
 * chiffres commençant par 0. Pour la Côte d'Ivoire, seuls les mobiles sont acceptés (préfixes 01, 05 et 07) : le
 * SMS de confirmation ne partirait pas vers un fixe. Les autres pays suivent la règle générale du format
 * international.
 *
 * <p>Même logique que la normalisation d'Identité, copiée ici : les modules ne partagent pas de bibliothèque.
 */
final class CustomerPhones {

    private static final Pattern SEPARATORS = Pattern.compile("[\\s.\\-()\\u00a0]");
    private static final Pattern LOCAL_CI = Pattern.compile("0\\d{9}");
    private static final Pattern MOBILE_CI = Pattern.compile("\\+225(01|05|07)\\d{8}");
    private static final Pattern E164 = Pattern.compile("\\+[1-9]\\d{7,14}");

    private CustomerPhones() {}

    /** Le numéro normalisé, ou vide s'il n'est pas valable. */
    static Optional<String> normalize(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String number = SEPARATORS.matcher(raw.strip()).replaceAll("");
        if (number.startsWith("00")) {
            number = "+" + number.substring(2);
        } else if (LOCAL_CI.matcher(number).matches()) {
            number = "+225" + number;
        }
        boolean valid = number.startsWith("+225")
                ? MOBILE_CI.matcher(number).matches()
                : E164.matcher(number).matches();
        return valid ? Optional.of(number) : Optional.empty();
    }
}
