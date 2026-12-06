package ci.butiki.identity.account;

import java.util.regex.Pattern;

/**
 * Normalise un numéro de téléphone au format E.164 ({@code +2250712345678}), seul format enregistré.
 *
 * <p>Accepte la saisie courante : espaces, points, tirets, préfixe « 00 ». Un numéro sans indicatif de 10 chiffres est
 * considéré comme ivoirien (numérotation à 10 chiffres depuis 2021).
 */
public final class PhoneNumbers {

    private static final Pattern E164 = Pattern.compile("\\+[1-9]\\d{7,14}");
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
        if (!E164.matcher(number).matches()) {
            throw new IllegalArgumentException("Numéro de téléphone invalide");
        }
        return number;
    }
}
