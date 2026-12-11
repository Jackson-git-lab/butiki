package ci.butiki.identity.account;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Normalise un numéro de téléphone au format E.164 ({@code +2250712345678}), seul format enregistré.
 *
 * <p>Accepte la saisie courante : espaces, points, tirets, préfixe « 00 ». Un numéro sans indicatif de 10 chiffres est
 * considéré comme ivoirien (numérotation à 10 chiffres depuis 2021). Le pays se déduit de l'indicatif.
 *
 * <p>Pour les pays couverts par Butiki, seul un mobile valide est accepté (le code de connexion part par SMS) ; pour
 * les autres indicatifs, tout numéro valide selon libphonenumber.
 */
public final class PhoneNumbers {

    /** Pays couverts par Butiki (contracts/countries.json). */
    private static final Set<String> COVERED_REGIONS =
            Set.of("CI", "SN", "ML", "BF", "NE", "CM", "GN", "GM", "SL", "UG");

    private static final PhoneNumberUtil UTIL = PhoneNumberUtil.getInstance();
    private static final Pattern SEPARATORS = Pattern.compile("[\\s.\\-()\\u00a0]");
    private static final Pattern LOCAL_CI = Pattern.compile("0\\d{9}");

    private PhoneNumbers() {}

    public static String normalize(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Numéro de téléphone manquant");
        }
        String number = SEPARATORS.matcher(raw.strip()).replaceAll("");
        if (number.startsWith("00")) {
            number = "+" + number.substring(2);
        } else if (LOCAL_CI.matcher(number).matches()) {
            number = "+225" + number;
        }
        if (!number.startsWith("+")) {
            throw new IllegalArgumentException("Numéro de téléphone invalide");
        }
        try {
            PhoneNumber parsed = UTIL.parse(number, null);
            if (!UTIL.isValidNumber(parsed)) {
                throw new IllegalArgumentException("Numéro de téléphone invalide");
            }
            String region = UTIL.getRegionCodeForNumber(parsed);
            if (COVERED_REGIONS.contains(region) && !isMobile(UTIL.getNumberType(parsed))) {
                throw new IllegalArgumentException("Numéro de téléphone invalide");
            }
            return UTIL.format(parsed, PhoneNumberFormat.E164);
        } catch (NumberParseException e) {
            throw new IllegalArgumentException("Numéro de téléphone invalide");
        }
    }

    private static boolean isMobile(PhoneNumberType type) {
        return type == PhoneNumberType.MOBILE || type == PhoneNumberType.FIXED_LINE_OR_MOBILE;
    }
}
