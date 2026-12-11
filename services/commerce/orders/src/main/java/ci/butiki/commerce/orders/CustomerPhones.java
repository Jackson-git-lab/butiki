package ci.butiki.commerce.orders;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Numéro de téléphone du client, ramené au format international ({@code +2250712345678}).
 *
 * <p>Accepte la saisie courante : espaces, points, tirets, parenthèses, préfixe « 00 », ou numéro ivoirien à 10
 * chiffres commençant par 0. Le pays se déduit de l'indicatif. Pour les pays couverts par Butiki, seuls les mobiles
 * valides sont acceptés (le SMS de confirmation ne partirait pas vers un fixe) ; pour les autres indicatifs, tout
 * numéro valide selon libphonenumber.
 *
 * <p>Même logique que la normalisation d'Identité, copiée ici : les modules ne partagent pas de bibliothèque.
 */
final class CustomerPhones {

    /** Pays couverts par Butiki (contracts/countries.json). */
    private static final Set<String> COVERED_REGIONS =
            Set.of("CI", "SN", "ML", "BF", "NE", "CM", "GN", "GM", "SL", "UG");

    private static final PhoneNumberUtil UTIL = PhoneNumberUtil.getInstance();
    private static final Pattern SEPARATORS = Pattern.compile("[\\s.\\-()\\u00a0]");
    private static final Pattern LOCAL_CI = Pattern.compile("0\\d{9}");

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
        if (!number.startsWith("+")) {
            return Optional.empty();
        }
        try {
            PhoneNumber parsed = UTIL.parse(number, null);
            if (!UTIL.isValidNumber(parsed)) {
                return Optional.empty();
            }
            if (COVERED_REGIONS.contains(UTIL.getRegionCodeForNumber(parsed)) && !isMobile(parsed)) {
                return Optional.empty();
            }
            return Optional.of(UTIL.format(parsed, PhoneNumberFormat.E164));
        } catch (NumberParseException e) {
            return Optional.empty();
        }
    }

    private static boolean isMobile(PhoneNumber number) {
        PhoneNumberType type = UTIL.getNumberType(number);
        return type == PhoneNumberType.MOBILE || type == PhoneNumberType.FIXED_LINE_OR_MOBILE;
    }
}
