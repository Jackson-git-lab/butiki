package ci.butiki.notifications;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import java.util.Map;
import java.util.Optional;

/**
 * Pays couverts par Butiki et leur langue. Les valeurs reprennent {@code contracts/countries.json} ; un test vérifie
 * que les deux restent identiques. La langue d'un message est celle du pays de la boutique ; à défaut, celle de l'indicatif.
 */
public final class Countries {

    /** Code ISO 3166-1 alpha-2 → langue (fr ou en). */
    static final Map<String, String> LANGUAGES = Map.of(
            "CI", "fr", "SN", "fr", "ML", "fr", "BF", "fr", "NE", "fr", "CM", "fr", "GN", "fr", "GM", "en", "SL", "en",
            "UG", "en");

    public static final String DEFAULT_LANGUAGE = "fr";

    private static final PhoneNumberUtil PHONES = PhoneNumberUtil.getInstance();

    private Countries() {}

    public static boolean covers(String code) {
        return LANGUAGES.containsKey(code);
    }

    /** Pays (ISO) d'un numéro E.164, vide si le numéro est illisible ou sans pays. */
    public static Optional<String> regionOf(String e164) {
        try {
            return Optional.ofNullable(PHONES.getRegionCodeForNumber(PHONES.parse(e164, null)))
                    .filter(region -> !PhoneNumberUtil.REGION_CODE_FOR_NON_GEO_ENTITY.equals(region));
        } catch (NumberParseException e) {
            return Optional.empty();
        }
    }

    /** Langue du pays de la boutique ; si ce pays est absent ou inconnu, celle de l'indicatif du destinataire. */
    public static String languageOf(String shopCountry, String e164) {
        String language = shopCountry == null ? null : LANGUAGES.get(shopCountry);
        return language != null ? language : languageOf(e164);
    }

    /** Langue du pays de l'indicatif ; français si le pays n'est pas couvert. */
    public static String languageOf(String e164) {
        return regionOf(e164).map(LANGUAGES::get).orElse(DEFAULT_LANGUAGE);
    }
}
