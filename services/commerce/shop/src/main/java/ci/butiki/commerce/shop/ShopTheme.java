package ci.butiki.commerce.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Apparence de la boutique, enregistrée en JSON (colonne {@code theme}) : elle n'est jamais utilisée dans une
 * recherche, et ses réglages évolueront sans migration.
 *
 * @param revision augmente à chaque enregistrement ; la vitrine s'en sert dans ses clés de cache, une nouvelle
 *     apparence n'est donc jamais masquée par l'ancienne
 * @param primaryColor couleur des boutons, {@code #rrggbb}
 * @param logoUrl adresse du logo, ou {@code null}
 * @param bannerUrl image en haut de l'accueil, ou {@code null}
 * @param tagline phrase d'accueil (bas de page, résultats de recherche)
 * @param about texte de la page « À propos »
 * @param contact page « Contact », reprise en bas de chaque page
 */
public record ShopTheme(
        Integer revision,
        String primaryColor,
        String logoUrl,
        String bannerUrl,
        String tagline,
        String about,
        Contact contact) {

    public record Contact(String phone, String address, String hours) {}

    public static final ShopTheme DEFAULT = new ShopTheme("#3a2fa8", null);

    static final Pattern COLOR = Pattern.compile("^#[0-9a-fA-F]{6}$");
    static final int TAGLINE_MAX = 120;
    static final int ABOUT_MAX = 4000;

    public ShopTheme(String primaryColor, String logoUrl) {
        this(1, primaryColor, logoUrl, null, null, null, null);
    }

    /** Champs vides ramenés à {@code null}, couleur en minuscules. */
    ShopTheme normalized() {
        Contact c = contact == null
                ? null
                : new Contact(blank(contact.phone()), blank(contact.address()), blank(contact.hours()));
        if (c != null && c.phone() == null && c.address() == null && c.hours() == null) {
            c = null;
        }
        return new ShopTheme(
                revision == null ? 1 : revision,
                primaryColor == null ? null : primaryColor.strip().toLowerCase(),
                blank(logoUrl),
                blank(bannerUrl),
                blank(tagline),
                blank(about),
                c);
    }

    List<String> invalidFields() {
        var invalid = new ArrayList<String>();
        if (primaryColor == null || !COLOR.matcher(primaryColor).matches()) {
            invalid.add("primaryColor");
        }
        if (!isImageUrl(logoUrl)) {
            invalid.add("logoUrl");
        }
        if (!isImageUrl(bannerUrl)) {
            invalid.add("bannerUrl");
        }
        if (tagline != null && tagline.length() > TAGLINE_MAX) {
            invalid.add("tagline");
        }
        if (about != null && about.length() > ABOUT_MAX) {
            invalid.add("about");
        }
        if (contact != null) {
            if (contact.phone() != null && !contact.phone().matches("^\\+?[0-9 ]{8,20}$")) {
                invalid.add("contact.phone");
            }
            if (contact.address() != null && contact.address().length() > 200) {
                invalid.add("contact.address");
            }
            if (contact.hours() != null && contact.hours().length() > 120) {
                invalid.add("contact.hours");
            }
        }
        return invalid;
    }

    ShopTheme withRevision(int revision) {
        return new ShopTheme(revision, primaryColor, logoUrl, bannerUrl, tagline, about, contact);
    }

    int currentRevision() {
        return revision == null ? 1 : revision;
    }

    /**
     * Forme d'une adresse : web, jamais un « javascript: » ou un « data: ». L'origine est vérifiée à
     * l'enregistrement ({@link Shop#changeAppearance}).
     */
    private static boolean isImageUrl(String url) {
        return url == null || (url.length() <= 500 && url.matches("^https?://[^\\s\"'<>]+$"));
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
