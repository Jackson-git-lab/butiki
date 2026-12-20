package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class CsvTableTest {

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void readsSemicolonFileWithBom() {
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] body = utf8("référence;nom;prix\r\nA1;Robe;15000\r\nA2;Pagne;8000\r\n");
        byte[] file = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, file, 0, bom.length);
        System.arraycopy(body, 0, file, bom.length, body.length);

        var table = CsvTable.parse(file);

        assertThat(table.delimiter()).isEqualTo(';');
        assertThat(table.header()).containsExactly("référence", "nom", "prix");
        assertThat(table.rows()).hasSize(2);
        assertThat(table.rows().get(1).cells()).containsExactly("A2", "Pagne", "8000");
        assertThat(table.rows().get(1).line()).isEqualTo(3);
    }

    @Test
    void detectsCommaSeparatedFileWithoutBom() {
        var table = CsvTable.parse(utf8("sku,name,price\nA1,Robe,15000\n"));

        assertThat(table.delimiter()).isEqualTo(',');
        assertThat(table.rows().getFirst().cells()).containsExactly("A1", "Robe", "15000");
    }

    @Test
    void keepsQuotedSeparatorsQuotesAndNewlines() {
        var table = CsvTable.parse(
                utf8("sku;name;description\nA1;\"Robe; wax\";\"Ligne 1\nLigne \"\"2\"\"\"\nA2;Pagne;x\n"));

        assertThat(table.rows().getFirst().cells().get(1)).isEqualTo("Robe; wax");
        assertThat(table.rows().getFirst().cells().get(2)).isEqualTo("Ligne 1\nLigne \"2\"");
        // La ligne suivante garde son vrai numéro dans le fichier : la cellule d'avant en couvre deux.
        assertThat(table.rows().get(1).line()).isEqualTo(4);
    }

    @Test
    void keepsEmptyCellsBetweenDoubledSeparators() {
        var table = CsvTable.parse(utf8("sku;name;description;price\nA1;Robe;;15000\nA2;Pagne;;;\n"));

        assertThat(table.rows().get(0).cells()).containsExactly("A1", "Robe", "", "15000");
        assertThat(table.rows().get(1).cells()).containsExactly("A2", "Pagne", "", "", "");
    }

    @Test
    void skipsBlankLinesAndHandlesOldMacLineEnds() {
        var table = CsvTable.parse(utf8("sku;name\rA1;Robe\r\r;;\rA2;Pagne"));

        assertThat(table.rows()).extracting(r -> r.cells().getFirst()).containsExactly("A1", "A2");
    }

    @Test
    void refusesBytesThatAreNotUtf8() {
        byte[] latin1 = "sku;nom\nA1;Robe é\n".getBytes(StandardCharsets.ISO_8859_1);

        assertThatThrownBy(() -> CsvTable.parse(latin1))
                .isInstanceOfSatisfying(
                        ImportRejectedException.class, e -> assertThat(e.code()).isEqualTo("import.invalid-encoding"));
    }

    @Test
    void refusesBinaryAndUnclosedQuotesAndEmptyFiles() {
        assertThatThrownBy(() -> CsvTable.parse(new byte[] {'a', 0, 'b'}))
                .isInstanceOfSatisfying(
                        ImportRejectedException.class, e -> assertThat(e.code()).isEqualTo("import.malformed"));
        assertThatThrownBy(() -> CsvTable.parse(utf8("sku;name\nA1;\"Robe\n")))
                .isInstanceOfSatisfying(
                        ImportRejectedException.class, e -> assertThat(e.code()).isEqualTo("import.malformed"));
        assertThatThrownBy(() -> CsvTable.parse(utf8("\n\n  \n")))
                .isInstanceOfSatisfying(
                        ImportRejectedException.class, e -> assertThat(e.code()).isEqualTo("import.empty"));
    }

    @Test
    void refusesTooManyRowsColumnsAndLongCells() {
        var rows = new StringBuilder("sku;name;price\n");
        for (int i = 0; i <= ImportLimits.MAX_ROWS; i++) {
            rows.append("A").append(i).append(";N;1\n");
        }
        assertThatThrownBy(() -> CsvTable.parse(utf8(rows.toString())))
                .isInstanceOfSatisfying(
                        ImportRejectedException.class, e -> assertThat(e.code()).isEqualTo("import.too-many-rows"));

        String columns = String.join(";", java.util.Collections.nCopies(ImportLimits.MAX_COLUMNS + 1, "c"));
        assertThatThrownBy(() -> CsvTable.parse(utf8(columns + "\n")))
                .isInstanceOfSatisfying(
                        ImportRejectedException.class, e -> assertThat(e.code()).isEqualTo("import.too-many-columns"));

        String cell = "x".repeat(ImportLimits.MAX_CELL_LENGTH + 1);
        assertThatThrownBy(() -> CsvTable.parse(utf8("sku;name\nA1;" + cell + "\n")))
                .isInstanceOfSatisfying(
                        ImportRejectedException.class, e -> assertThat(e.code()).isEqualTo("import.cell-too-long"));
    }

    @Test
    void acceptsExactlyTheMaximumNumberOfRows() {
        var rows = new StringBuilder("sku;name;price\n");
        for (int i = 0; i < ImportLimits.MAX_ROWS; i++) {
            rows.append("A").append(i).append(";N;1\n");
        }

        assertThat(CsvTable.parse(utf8(rows.toString())).rows()).hasSize(ImportLimits.MAX_ROWS);
    }
}
