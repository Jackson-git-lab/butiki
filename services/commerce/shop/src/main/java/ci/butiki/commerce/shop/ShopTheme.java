package ci.butiki.commerce.shop;

/**
 * Apparence de la boutique, enregistrée en JSON (colonne {@code theme}) : elle n'est jamais utilisée dans une
 * recherche, et ses réglages évolueront sans migration.
 *
 * @param primaryColor couleur des boutons, {@code #rrggbb}
 * @param logoUrl adresse du logo, ou {@code null}
 */
public record ShopTheme(String primaryColor, String logoUrl) {

    public static final ShopTheme DEFAULT = new ShopTheme("#3a2fa8", null);
}
