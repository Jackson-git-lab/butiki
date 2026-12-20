package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class CsvWriterTest {

    @Test
    void neutralisesCellsASpreadsheetWouldReadAsFormulas() {
        var writer = new CsvWriter(';');

        assertThat(writer.cell("=SOMME(A1:A2)")).isEqualTo("'=SOMME(A1:A2)");
        assertThat(writer.cell("+221 77 00 00 00")).isEqualTo("'+221 77 00 00 00");
        assertThat(writer.cell("-2+3")).isEqualTo("'-2+3");
        assertThat(writer.cell("@cmd")).isEqualTo("'@cmd");
        assertThat(writer.cell("\t=1")).startsWith("'");
        assertThat(writer.cell("Robe = jolie")).isEqualTo("Robe = jolie");
    }

    @Test
    void quotesWhatNeedsIt() {
        var writer = new CsvWriter(';');

        assertThat(writer.cell("a;b")).isEqualTo("\"a;b\"");
        assertThat(writer.cell("dit \"oui\"")).isEqualTo("\"dit \"\"oui\"\"\"");
        assertThat(writer.cell("deux\nlignes")).isEqualTo("\"deux\nlignes\"");
        assertThat(writer.cell(null)).isEmpty();
    }

    @Test
    void writesAnUtf8BomAndWindowsLineEnds() {
        byte[] bytes = new CsvWriter(',').row(List.of("a", "é")).bytes();

        assertThat(bytes).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
        assertThat(new String(bytes, StandardCharsets.UTF_8)).isEqualTo("\uFEFFa,é\r\n");
    }

    @Test
    void theTemplateCanBeReadBackByTheImport() {
        var table = CsvTable.parse(ImportTemplate.bytes());
        var plan = ImportPlan.build(table, 0);

        assertThat(plan.lines()).allSatisfy(l -> assertThat(l.errors).isEmpty());
        assertThat(plan.products()).hasSize(2);
    }
}
