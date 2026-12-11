package ci.butiki.commerce.tenancy;

import java.time.ZoneId;
import java.util.Currency;
import java.util.Locale;

/**
 * Pays couverts par Butiki. Les valeurs reprennent {@code contracts/countries.json}, le référentiel
 * commun au front et au back ; un test vérifie que les deux restent identiques.
 */
public enum Country {
    CI("Côte d’Ivoire", "225", "XOF", 0, "fr", "Africa/Abidjan", true),
    SN("Sénégal", "221", "XOF", 0, "fr", "Africa/Dakar", false),
    ML("Mali", "223", "XOF", 0, "fr", "Africa/Bamako", false),
    BF("Burkina Faso", "226", "XOF", 0, "fr", "Africa/Ouagadougou", false),
    NE("Niger", "227", "XOF", 0, "fr", "Africa/Niamey", false),
    CM("Cameroun", "237", "XAF", 0, "fr", "Africa/Douala", false),
    GN("Guinée", "224", "GNF", 0, "fr", "Africa/Conakry", false),
    GM("Gambie", "220", "GMD", 2, "en", "Africa/Banjul", false),
    SL("Sierra Leone", "232", "SLE", 2, "en", "Africa/Freetown", false),
    UG("Ouganda", "256", "UGX", 0, "en", "Africa/Kampala", false);

    private final String displayName;
    private final String dialCode;
    private final Currency currency;
    private final int currencyExponent;
    private final Locale language;
    private final ZoneId timeZone;
    private final boolean open;

    Country(
            String displayName,
            String dialCode,
            String currency,
            int currencyExponent,
            String language,
            String timeZone,
            boolean open) {
        this.displayName = displayName;
        this.dialCode = dialCode;
        this.currency = Currency.getInstance(currency);
        this.currencyExponent = currencyExponent;
        this.language = Locale.forLanguageTag(language);
        this.timeZone = ZoneId.of(timeZone);
        this.open = open;
    }

    /** Pays du code ISO 3166-1 alpha-2 donné ; refuse un code inconnu. */
    public static Country of(String code) {
        try {
            return valueOf(code);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException("Pays inconnu : " + code);
        }
    }

    public String code() {
        return name();
    }

    public String displayName() {
        return displayName;
    }

    /** Indicatif téléphonique, sans le +. */
    public String dialCode() {
        return dialCode;
    }

    public Currency currency() {
        return currency;
    }

    /** Décimales de la devise (ISO 4217) : les montants sont stockés en unités mineures. */
    public int currencyExponent() {
        return currencyExponent;
    }

    /** Langue par défaut de la vitrine. */
    public Locale language() {
        return language;
    }

    public ZoneId timeZone() {
        return timeZone;
    }

    /** Pays proposé à l'inscription. */
    public boolean open() {
        return open;
    }
}
