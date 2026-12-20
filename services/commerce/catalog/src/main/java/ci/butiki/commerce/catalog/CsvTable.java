package ci.butiki.commerce.catalog;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Un fichier CSV lu en mémoire : UTF-8 avec ou sans BOM, séparateur « ; » ou « , » deviné sur l'en-tête, guillemets
 * à la RFC 4180 (séparateurs, guillemets doublés et sauts de ligne dans une cellule). Les bornes de
 * {@link ImportLimits} sont vérifiées en lisant, pas après.
 *
 * @param header cellules de l'en-tête
 * @param rows lignes de données, les lignes vides sautées
 */
record CsvTable(char delimiter, List<String> header, List<Row> rows) {

    /** @param line numéro de la ligne du fichier où commence la ligne (l'en-tête est la ligne 1) */
    record Row(int line, List<String> cells) {}

    static CsvTable parse(byte[] bytes) {
        String text = decode(bytes);
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }
        if (text.indexOf('\0') >= 0) {
            throw malformed("Le fichier n'est pas un fichier texte");
        }
        char delimiter = detectDelimiter(text);
        var records = new ArrayList<Row>();
        var cells = new ArrayList<String>();
        var cell = new StringBuilder();
        int line = 1;
        int recordLine = 1;
        boolean quoted = false;
        boolean cellWasQuoted = false;
        int length = text.length();
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < length && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    if (c == '\n') {
                        line++;
                    }
                    cell.append(c);
                }
            } else if (c == '"' && cell.isEmpty() && !cellWasQuoted) {
                quoted = true;
                cellWasQuoted = true;
            } else if (c == delimiter) {
                endCell(cells, cell, recordLine);
                cellWasQuoted = false;
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < length && text.charAt(i + 1) == '\n') {
                    i++;
                }
                endCell(cells, cell, recordLine);
                cellWasQuoted = false;
                endRecord(records, cells, recordLine);
                line++;
                recordLine = line;
            } else {
                cell.append(c);
            }
            if (cell.length() > ImportLimits.MAX_CELL_LENGTH) {
                throw ImportRejectedException.file(
                        "import.cell-too-long",
                        "Une cellule dépasse " + ImportLimits.MAX_CELL_LENGTH + " caractères (ligne " + recordLine
                                + ")",
                        Map.of("line", recordLine));
            }
        }
        if (quoted) {
            throw malformed("Guillemet non refermé à la ligne " + recordLine);
        }
        if (!cell.isEmpty() || !cells.isEmpty()) {
            endCell(cells, cell, recordLine);
            endRecord(records, cells, recordLine);
        }
        if (records.isEmpty()) {
            throw ImportRejectedException.file("import.empty", "Le fichier est vide");
        }
        Row header = records.getFirst();
        List<Row> data = records.subList(1, records.size());
        if (data.size() > ImportLimits.MAX_ROWS) {
            throw ImportRejectedException.file(
                    "import.too-many-rows",
                    "Au plus " + ImportLimits.MAX_ROWS + " lignes par fichier",
                    Map.of("maxRows", ImportLimits.MAX_ROWS));
        }
        return new CsvTable(delimiter, header.cells(), List.copyOf(data));
    }

    private static void endCell(List<String> cells, StringBuilder cell, int recordLine) {
        if (cells.size() >= ImportLimits.MAX_COLUMNS) {
            throw ImportRejectedException.file(
                    "import.too-many-columns",
                    "Au plus " + ImportLimits.MAX_COLUMNS + " colonnes (ligne " + recordLine + ")",
                    Map.of("maxColumns", ImportLimits.MAX_COLUMNS));
        }
        cells.add(cell.toString());
        cell.setLength(0);
    }

    private static void endRecord(List<Row> records, List<String> cells, int recordLine) {
        boolean blank = cells.stream().allMatch(String::isBlank);
        if (!blank) {
            records.add(new Row(recordLine, List.copyOf(cells)));
            // Les lignes de données sont comptées en lisant : un fichier piégé n'est pas lu jusqu'au bout.
            if (records.size() > ImportLimits.MAX_ROWS + 1) {
                throw ImportRejectedException.file(
                        "import.too-many-rows",
                        "Au plus " + ImportLimits.MAX_ROWS + " lignes par fichier",
                        Map.of("maxRows", ImportLimits.MAX_ROWS));
            }
        }
        cells.clear();
    }

    private static String decode(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            throw ImportRejectedException.file("import.invalid-encoding", "Le fichier doit être enregistré en UTF-8");
        }
    }

    /** « ; » ou « , » : celui qui revient le plus dans l'en-tête, hors guillemets ; « ; » à égalité. */
    private static char detectDelimiter(String text) {
        int semicolons = 0;
        int commas = 0;
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                quoted = !quoted;
            } else if (!quoted && (c == '\n' || c == '\r')) {
                break;
            } else if (!quoted && c == ';') {
                semicolons++;
            } else if (!quoted && c == ',') {
                commas++;
            }
        }
        return commas > semicolons ? ',' : ';';
    }

    private static ImportRejectedException malformed(String message) {
        return ImportRejectedException.file("import.malformed", message);
    }
}
