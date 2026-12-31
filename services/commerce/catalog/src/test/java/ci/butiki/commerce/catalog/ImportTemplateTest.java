package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ImportTemplateTest {

    @Test
    void theTemplateCanBeReadBackByTheImport() {
        var table = CsvTable.parse(ImportTemplate.bytes());
        var plan = ImportPlan.build(table, 0);

        assertThat(plan.lines()).allSatisfy(l -> assertThat(l.errors).isEmpty());
        assertThat(plan.products()).hasSize(2);
    }
}
