package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ci.butiki.commerce.catalog.ImportReport.Issue;
import ci.butiki.commerce.catalog.ImportReport.Status;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ImportPlanTest {

    private static ImportPlan plan(String csv) {
        return ImportPlan.build(CsvTable.parse(csv.getBytes(StandardCharsets.UTF_8)), 0);
    }

    private static List<String> codes(ImportPlan.Line line) {
        return line.errors.stream().map(Issue::code).toList();
    }

    @Test
    void readsASimpleProductWithFrenchHeaders() {
        var plan =
                plan("Référence;Nom;Description;Prix;Stock;Catégorie\nROBE;Robe en wax;Coupe droite;15 000;8;Robes\n");

        assertThat(plan.lines().getFirst().errors).isEmpty();
        assertThat(plan.products()).singleElement().satisfies(p -> {
            assertThat(p.sku()).isEqualTo("ROBE");
            assertThat(p.name()).isEqualTo("Robe en wax");
            assertThat(p.description()).isEqualTo("Coupe droite");
            assertThat(p.price()).isEqualTo(15000);
            assertThat(p.stock()).isEqualTo(8);
            assertThat(p.categoryName()).isEqualTo("Robes");
            assertThat(p.variants()).isEmpty();
        });
    }

    @Test
    void readsEnglishHeadersInAnyOrderAndIgnoresUnknownColumns() {
        var plan = plan("PRICE,Name,notes,SKU\n1500,Pagne,à voir,P1\n");

        assertThat(plan.products()).singleElement().satisfies(p -> {
            assertThat(p.sku()).isEqualTo("P1");
            assertThat(p.price()).isEqualTo(1500);
        });
    }

    @Test
    void refusesAFileWithoutRequiredColumns() {
        assertThatThrownBy(() -> plan("nom;prix\nRobe;1500\n"))
                .isInstanceOfSatisfying(ImportRejectedException.class, e -> {
                    assertThat(e.code()).isEqualTo("import.missing-columns");
                    assertThat(e.properties()).containsEntry("columns", List.of("sku"));
                });
        assertThatThrownBy(() -> plan("sku;ref;nom;prix\nA;B;Robe;1\n"))
                .isInstanceOfSatisfying(
                        ImportRejectedException.class, e -> assertThat(e.code()).isEqualTo("import.duplicate-column"));
    }

    @Test
    void reportsEachInvalidLineWithItsColumn() {
        var plan = plan("""
                sku;nom;prix;stock
                A1;R;15000;1
                A2;Robe;abc;1
                A3;Robe;1500;-2
                ;Robe;1500;1
                A5;Robe;1500,5;1
                A6;Robe;1500;1
                """);

        assertThat(plan.line(2).errors)
                .extracting(Issue::column, Issue::code)
                .containsExactly(tuple("name", "too-short"));
        assertThat(plan.line(3).errors)
                .extracting(Issue::column, Issue::code)
                .containsExactly(tuple("price", "invalid-number"));
        assertThat(plan.line(4).errors)
                .extracting(Issue::column, Issue::code)
                .containsExactly(tuple("stock", "negative"));
        assertThat(plan.line(5).errors)
                .extracting(Issue::column, Issue::code)
                .containsExactly(tuple("sku", "required"));
        assertThat(plan.line(6).errors)
                .extracting(Issue::column, Issue::code)
                .containsExactly(tuple("price", "too-many-decimals"));
        assertThat(plan.line(7).errors).isEmpty();
        assertThat(plan.products()).extracting(ImportPlan.Product::sku).containsExactly("A6");
    }

    private static org.assertj.core.groups.Tuple tuple(Object... values) {
        return org.assertj.core.api.Assertions.tuple(values);
    }

    @Test
    void refusesCellsThatSpreadsheetsWouldReadAsFormulas() {
        var plan = plan(
                "sku;nom;description;prix\nA1;=HYPERLINK(\"http://x\");ok;1500\nA2;Robe;+33 1;1500\nA3;@x;ok;1500\nA4;-5% Robe;ok;1500\n");

        for (int line = 2; line <= 5; line++) {
            assertThat(codes(plan.line(line))).as("ligne %d", line).containsExactly("formula");
        }
        assertThat(plan.products()).isEmpty();
    }

    @Test
    void keepsAccentsQuotesEmojiAndNewlinesInText() {
        var plan = plan("sku;nom;description;prix\nA1;Pagne « Dà » 🌍;\"Ligne 1\nLigne \"\"2\"\"\";1500\n");

        assertThat(plan.products()).singleElement().satisfies(p -> {
            assertThat(p.name()).isEqualTo("Pagne « Dà » 🌍");
            assertThat(p.description()).isEqualTo("Ligne 1\nLigne \"2\"");
        });
    }

    @Test
    void groupsVariantRowsUnderTheirSku() {
        var plan = plan("""
                sku;nom;prix;stock;option;valeur
                TEE;T-shirt;6500;5;Taille;M
                tee;;;12;Taille;L
                TEE;;7000;1;Taille;XL
                """);

        assertThat(plan.lines()).allSatisfy(l -> assertThat(l.errors).isEmpty());
        assertThat(plan.products()).singleElement().satisfies(p -> {
            assertThat(p.price()).isEqualTo(6500);
            assertThat(p.stock()).isNull();
            assertThat(p.variants())
                    .containsExactly(
                            new ImportPlan.Variant(Map.of("Taille", "M"), null, 5),
                            new ImportPlan.Variant(Map.of("Taille", "L"), null, 12),
                            new ImportPlan.Variant(Map.of("Taille", "XL"), 7000L, 1));
            assertThat(p.ownedLines()).containsExactly(2, 3, 4);
        });
    }

    @Test
    void acceptsAProductRowFollowedByVariantRowsAndSeveralOptions() {
        var plan = plan("""
                sku;nom;prix;stock;option;valeur
                TEE;T-shirt;6500;9;;
                TEE;;;2;Taille|Couleur;M|Rouge
                """);

        assertThat(plan.lines()).allSatisfy(l -> assertThat(l.errors).isEmpty());
        assertThat(plan.line(2).warnings).extracting(Issue::code).containsExactly("stock-ignored");
        assertThat(plan.products().getFirst().variants())
                .containsExactly(new ImportPlan.Variant(Map.of("Taille", "M", "Couleur", "Rouge"), null, 2));
    }

    @Test
    void refusesDuplicateAndMixedVariantsAndSkipsTheRestOfTheProduct() {
        var plan = plan("""
                sku;nom;prix;stock;option;valeur
                A;Robe;1500;1;Taille;M
                A;;;1;Taille;m
                A;;;1;;
                B;Pagne;1500;1;;
                B;Pagne;1500;1;;
                C;Jupe;1500;1;Taille;
                """);

        assertThat(codes(plan.line(3))).containsExactly("duplicate-variant");
        assertThat(codes(plan.line(4))).containsExactly("mixed-variants");
        assertThat(codes(plan.line(6))).containsExactly("duplicate-sku");
        assertThat(codes(plan.line(7))).containsExactly("option-mismatch");
        assertThat(plan.line(2).status).isEqualTo(Status.SKIPPED);
        assertThat(plan.line(5).status).isEqualTo(Status.SKIPPED);
        assertThat(plan.products()).isEmpty();
    }

    @Test
    void refusesALineThatContradictsTheFirstLineOfItsSku() {
        var plan = plan(
                "sku;nom;prix;categorie;option;valeur\nA;Robe;1500;Robes;Taille;M\nA;Autre nom;1500;Hauts;Taille;L\n");

        assertThat(plan.line(3).errors).extracting(Issue::column).containsExactly("name", "category");
    }

    @Test
    void collectsImageAddressesWithoutJudgingThem() {
        var plan = plan("sku;nom;prix;option;valeur;image\n"
                + "A;Robe;1500;Taille;M;https://exemple.test/a.jpg | http://127.0.0.1/x.png https://exemple.test/a.jpg\n"
                + "A;Robe;1500;Taille;L;https://exemple.test/b.jpg\n");

        assertThat(plan.line(2).errors).isEmpty();
        assertThat(plan.line(2).warnings).isEmpty();
        assertThat(plan.products())
                .singleElement()
                .satisfies(p -> assertThat(p.images())
                        .extracting(ImportPlan.ImageRef::line, ImportPlan.ImageRef::url)
                        .containsExactly(
                                org.assertj.core.groups.Tuple.tuple(2, "https://exemple.test/a.jpg"),
                                org.assertj.core.groups.Tuple.tuple(2, "http://127.0.0.1/x.png"),
                                org.assertj.core.groups.Tuple.tuple(3, "https://exemple.test/b.jpg")));
    }

    @Test
    void readsAtMostTwentyAddressesPerCell() {
        var cell = java.util.stream.IntStream.range(0, 30)
                .mapToObj(i -> "https://exemple.test/" + i + ".jpg")
                .collect(java.util.stream.Collectors.joining("|"));

        assertThat(plan("sku;nom;prix;image\nA;Robe;1500;" + cell + "\n")
                        .products()
                        .getFirst()
                        .images())
                .hasSize(ImportPlan.MAX_IMAGES_PER_CELL);
    }

    @Test
    void refusesCellsBeyondTheHeader() {
        var plan = plan("sku;nom;prix\nA;Robe;1500;oups\nB;Robe;1500;;\n");

        assertThat(codes(plan.line(2))).containsExactly("extra-cells");
        assertThat(plan.line(3).errors).isEmpty();
    }
}
