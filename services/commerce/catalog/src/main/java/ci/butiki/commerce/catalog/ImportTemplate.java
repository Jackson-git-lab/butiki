package ci.butiki.commerce.catalog;

import ci.butiki.commerce.export.CsvWriter;
import java.util.Arrays;
import java.util.List;

/** Fichier modèle : l'en-tête et trois exemples (produit seul, produit à variantes). Ouvert tel quel dans Excel. */
final class ImportTemplate {

    private ImportTemplate() {}

    static byte[] bytes() {
        var writer = new CsvWriter(';');
        writer.row(
                Arrays.stream(ImportColumn.values()).map(c -> c.templateHeader).toList());
        writer.row(List.of(
                "ROBE-WAX", "Robe en wax", "Robe longue en wax, coupe droite", "15000", "8", "Robes", "", "", ""));
        writer.row(List.of("TEE-01", "T-shirt coton", "T-shirt coton bio", "6500", "5", "Hauts", "Taille", "M", ""));
        writer.row(List.of("TEE-01", "", "", "6500", "12", "", "Taille", "L", ""));
        return writer.bytes();
    }
}
