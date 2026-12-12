package ci.butiki.notifications;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Locale;

/**
 * Montant écrit pour un SMS : espace ou virgule ordinaire comme séparateur des milliers (les espaces insécables ne
 * sont pas dans l'alphabet GSM), décimales seulement s'il y en a.
 */
public final class Amounts {

    private Amounts() {}

    /**
     * @param minorAmount montant en unités mineures de la devise
     * @param currency code ISO 4217
     * @param language fr ou en
     */
    public static String format(long minorAmount, String currency, String language) {
        int digits = Math.max(Currency.getInstance(currency).getDefaultFractionDigits(), 0);
        BigDecimal value = BigDecimal.valueOf(minorAmount, digits);
        BigDecimal whole = value.setScale(0, RoundingMode.DOWN);
        int shown = value.compareTo(whole) == 0 ? 0 : digits;
        String number = String.format(Locale.ENGLISH, "%,." + shown + "f", value);
        if (!"en".equals(language)) {
            number = number.replace(',', ' ').replace('.', ',');
        }
        String label = currency.equals("XOF") || currency.equals("XAF") ? "FCFA" : currency;
        return number + " " + label;
    }
}
