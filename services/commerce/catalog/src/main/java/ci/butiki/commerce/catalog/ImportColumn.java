package ci.butiki.commerce.catalog;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Colonnes du fichier d'import, reconnues par leur en-tête en français ou en anglais (casse et accents libres). */
enum ImportColumn {
    SKU("sku", "reference", true, "reference", "ref", "sku"),
    NAME("name", "nom", true, "nom", "name", "produit", "product"),
    DESCRIPTION("description", "description", false, "description"),
    PRICE("price", "prix", true, "prix", "price"),
    STOCK("stock", "stock", false, "stock", "quantite", "quantity", "qty"),
    CATEGORY("category", "categorie", false, "categorie", "category"),
    OPTION("option", "option", false, "option", "options"),
    VALUE("value", "valeur", false, "valeur", "valeurs", "value", "values"),
    IMAGE("image", "image", false, "image", "imageurl", "urlimage", "urldelimage", "photo");

    /** Identifiant de la colonne dans les rapports d'erreur. */
    final String key;
    /** En-tête du modèle téléchargeable. */
    final String templateHeader;

    final boolean required;
    private final List<String> aliases;

    ImportColumn(String key, String templateHeader, boolean required, String... aliases) {
        this.key = key;
        this.templateHeader = templateHeader;
        this.required = required;
        this.aliases = List.of(aliases);
    }

    static Optional<ImportColumn> of(String header) {
        String normalized = normalize(header);
        for (ImportColumn column : values()) {
            if (column.aliases.contains(normalized)) {
                return Optional.of(column);
            }
        }
        return Optional.empty();
    }

    private static String normalize(String header) {
        return Normalizer.normalize(header == null ? "" : header, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }
}
