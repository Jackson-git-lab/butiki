package ci.butiki.commerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;

class ImportColumnTest {

    @ParameterizedTest
    @CsvSource({
        "Référence,SKU",
        "REF,SKU",
        "  Nom ,NAME",
        "Product,NAME",
        "PRIX,PRICE",
        "Quantité,STOCK",
        "Catégorie,CATEGORY",
        "Valeurs,VALUE",
        "URL de l'image,IMAGE",
        "Photo,IMAGE"
    })
    void recognisesHeadersIgnoringCaseAccentsAndPunctuation(String header, ImportColumn expected) {
        assertThat(ImportColumn.of(header)).contains(expected);
    }

    @Test
    void unknownOrMissingHeadersAreIgnored() {
        assertThat(ImportColumn.of("couleur")).isEmpty();
        assertThat(ImportColumn.of("")).isEmpty();
        assertThat(ImportColumn.of(null)).isEmpty();
    }

    @Test
    void requiredColumnsAreSkuNameAndPrice() {
        assertThat(ImportColumn.values())
                .filteredOn(c -> c.required)
                .containsExactly(ImportColumn.SKU, ImportColumn.NAME, ImportColumn.PRICE);
    }

    @Test
    void rejectionsCarryStatusCodeAndProperties() {
        var unavailable = ImportRejectedException.featureUnavailable();
        assertThat(unavailable.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(unavailable.code()).isEqualTo("plan.feature-unavailable");
        assertThat(unavailable.properties()).containsEntry("feature", "csv-import");

        var large = ImportRejectedException.tooLarge();
        assertThat(large.status()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
        assertThat(large.properties()).containsEntry("maxBytes", ImportLimits.MAX_BYTES);

        var quota = ImportRejectedException.quotaReached(3, 10);
        assertThat(quota.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(quota.properties()).containsEntry("remaining", 3).containsEntry("requested", 10);

        var file = ImportRejectedException.file("import.empty", "Vide");
        assertThat(file.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(file.getMessage()).isEqualTo("Vide");
        assertThat(file.properties()).isEmpty();
    }
}
