package ci.butiki.commerce.catalog;

import java.util.List;

/**
 * Résultat d'un import, ligne par ligne, identique en simulation et en import réel.
 *
 * @param created produits créés (ou à créer en simulation)
 * @param updated produits dont le contenu change
 * @param unchanged produits déjà conformes au fichier
 * @param failed lignes en erreur
 * @param skipped lignes valides d'un produit dont une autre ligne est en erreur : le produit n'est pas importé
 * @param categoriesCreated catégories absentes de la boutique, créées avec les produits
 */
record ImportReport(
        boolean dryRun,
        int totalLines,
        int created,
        int updated,
        int unchanged,
        int failed,
        int skipped,
        List<String> categoriesCreated,
        List<Line> lines) {

    enum Status {
        CREATED,
        UPDATED,
        UNCHANGED,
        ERROR,
        SKIPPED
    }

    /**
     * @param line numéro de ligne dans le fichier (l'en-tête est la ligne 1)
     * @param sku référence lue sur la ligne ; vide si elle manque
     */
    record Line(int line, String sku, Status status, List<Issue> errors, List<Issue> warnings) {}

    /**
     * @param column colonne concernée (sku, name, description, price, stock, category, option, value, image) ;
     *     {@code null} pour la ligne entière
     * @param code code stable, que le front traduit
     * @param message explication en français
     */
    record Issue(String column, String code, String message) {}
}
