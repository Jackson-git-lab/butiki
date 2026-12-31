package ci.butiki.commerce.export;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Écriture d'un CSV à ouvrir dans un tableur : une cellule qui commencerait par {@code = + - @} (ou une tabulation,
 * un retour à la ligne) serait lue comme une formule ; elle est précédée d'une apostrophe.
 */
public final class CsvWriter {

    private static final String BOM = "\uFEFF";

    private final char delimiter;
    private final StringBuilder out = new StringBuilder(BOM);

    public CsvWriter(char delimiter) {
        this.delimiter = delimiter;
    }

    public CsvWriter row(List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                out.append(delimiter);
            }
            out.append(cell(cells.get(i)));
        }
        out.append("\r\n");
        return this;
    }

    public byte[] bytes() {
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    String cell(String value) {
        String text = value == null ? "" : value;
        if (!text.isEmpty() && "=+-@\t\r\n".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        boolean quote = text.indexOf(delimiter) >= 0
                || text.indexOf('"') >= 0
                || text.indexOf('\n') >= 0
                || text.indexOf('\r') >= 0;
        return quote ? '"' + text.replace("\"", "\"\"") + '"' : text;
    }
}
